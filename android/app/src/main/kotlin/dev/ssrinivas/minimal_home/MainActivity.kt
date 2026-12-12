package dev.ssrinivas.minimal_home

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Native launcher entry point. One Activity, two kept-alive pages, no engine.
 * Installed apps, the platform battery and the wallpaper are all handled
 * directly here now; there is no MethodChannel bridge anymore.
 */
class MainActivity : Activity() {
    private lateinit var prefs: FlutterPrefs
    private lateinit var repo: AppsRepository
    private lateinit var palette: Palette

    private var homePage: HomePage? = null
    private var appsPage: AppsPage? = null
    private var host: FrameLayout? = null
    private var root: FrameLayout? = null

    private var pageIndex = 0
    private var homeSelected = 0
    private var appsSelected = 0
    private var uiLoaded = false
    private var loadingApps = false
    private var batteryLevel = -1
    private var charging = false
    private var receiverRegistered = false
    private var refreshAppsOnResume = false
    private var appMenuOverlay: FrameLayout? = null
    private var appMenuRows: List<AppMenuRow> = emptyList()
    private var appMenuActions: List<() -> Unit> = emptyList()
    private var appMenuIndex = 0
    private val appMenuOpen: Boolean get() = appMenuOverlay != null
    private var reorderMode = false
    private var reorderPackage: String? = null
    private var reorderSnapshot: List<String>? = null

    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private val clockTick = object : Runnable {
        override fun run() {
            if (pageIndex == 0) updateClock()
            val delay = 60_000L - (System.currentTimeMillis() % 60_000L) + 40L
            handler.postDelayed(this, delay)
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = readBattery(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = FlutterPrefs(this)
        repo = AppsRepository(this, prefs)
        palette = Palette(prefs.light, TerminalStyle.byId(prefs.styleId))

        window.setDecorFitsSystemWindows(false)
        buildUi()
        reloadApps(force = true)

        // Back never leaves the launcher. On 33+ this callback replaces the
        // legacy onBackPressed hook, so it must be registered explicitly.
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
            ) { handleBack() }
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        applyWindowColors()

        handler.removeCallbacks(clockTick)
        updateClock()
        handler.post(clockTick)

        if (!receiverRegistered) {
            registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { readBattery(it) }
            receiverRegistered = true
        }

        // Coming back to the launcher always starts on screen 1 with no stale
        // filter, exactly like the Flutter build.
        if (pageIndex != 0) goToPage(0, animate = false)
        reloadApps(force = refreshAppsOnResume)
        refreshAppsOnResume = false
    }

    override fun onPause() {
        closeAppMenu()
        handler.removeCallbacks(clockTick)
        if (receiverRegistered) {
            unregisterReceiver(batteryReceiver)
            receiverRegistered = false
        }
        appsPage?.hideKeyboard()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        executor.shutdownNow()
        super.onDestroy()
    }

    @SuppressLint("GestureBackNavigation")
    @Deprecated("Launcher back never leaves the app; it only returns to screen 1.")
    override fun onBackPressed() = handleBack()

    private fun handleBack() {
        if (appMenuOpen) {
            closeAppMenu()
            return
        }
        if (reorderMode) {
            endReorder(commit = false)
            return
        }
        if (favoritesOverlay != null) {
            closeFavorites(save = false)
            return
        }
        if (pageIndex != 0) goToPage(0)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    // ------------------------------------------------------------------ UI ---

    private fun buildUi() {
        closeAppMenu()
        appsPage?.let { appsSelected = it.selection() }

        val newHome = HomePage(
            this,
            palette,
            onUp = { moveHome(-1) },
            onDown = { moveHome(1) },
            onEnter = { enterHome() },
            onMenu = { toggleAppMenu(homePage?.selectedPackage(), reorder = true) },
            onSettings = { showSettings() },
            onPhone = { launchOrApps(AppsRepository.dialerPackages) },
            onCamera = { launchOrApps(AppsRepository.cameraPackages) },
        )
        val newApps = AppsPage(
            this,
            palette,
            onLaunch = { launch(it) },
            onMenu = { toggleAppMenu(appsPage?.selectedPackage()) },
            onMenuMove = { moveAppMenu(it) },
            onMenuEnter = { activateAppMenu() },
            onSettings = { showSettings() },
        )

        newHome.setFavorites(repo.favoriteRows)
        newHome.setSelected(homeSelected)
        newApps.setApps(repo.apps, uiLoaded)
        newApps.setSelection(appsSelected)
        newApps.revealSelection()

        val newHost = SwipeHost(this).apply {
            swipeEnabled = { appMenuOverlay == null && favoritesOverlay == null && !reorderMode }
            onPageSwipe = { goToPage(it) }
        }
        newHost.addView(newHome, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        newHost.addView(newApps, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        val newRoot = FrameLayout(this)
        newRoot.setBackgroundColor(palette.bg)
        newRoot.addView(newHost, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        if (palette.crt) {
            newRoot.addView(
                ScanlineView(this),
                FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
            )
        }

        homePage = newHome
        appsPage = newApps
        host = newHost
        root = newRoot
        setContentView(newRoot)
        wireInsets(newRoot)
        showPageImmediate(pageIndex)
        applyWindowColors()
        // A preset change rebuilds the view tree, so re-apply the clock and the
        // last known battery reading to the fresh header.
        updateClock()
        if (batteryLevel >= 0) newHome.setBattery(batteryLevel, charging)
    }

    private fun wireInsets(view: FrameLayout) {
        view.setOnApplyWindowInsetsListener { v, insets ->
            val nav = insets.getInsets(WindowInsets.Type.navigationBars()).bottom
            if (v.paddingBottom != nav) v.setPadding(0, 0, 0, nav)
            val ime = insets.getInsets(WindowInsets.Type.ime()).bottom
            val lift = if (ime <= 0) {
                0f
            } else {
                (ime - dp(146f)).coerceIn(0f, dp(220f))
            }
            appsPage?.setPadLift(lift)
            insets
        }
        view.requestApplyInsets()
    }

    private fun applyWindowColors() {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = palette.bg
        window.setBackgroundDrawable(ColorDrawable(palette.bg))
        val controller = window.insetsController ?: return
        controller.hide(WindowInsets.Type.statusBars())
        controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        val light = if (palette.light) WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS else 0
        controller.setSystemBarsAppearance(light, WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
    }

    private fun hideSystemUi() {
        window.insetsController?.hide(WindowInsets.Type.statusBars())
    }

    private fun goToPage(index: Int, animate: Boolean = true) {
        if (index == pageIndex) return
        closeAppMenu()
        endReorder(commit = true)
        val previous = pageIndex
        if (index == 0) {
            // Leaving screen 2 drops the filter and the keyboard so coming back
            // always starts from the full alphabetical list.
            appsPage?.resetSearch()
            appsSelected = appsPage?.selection() ?: appsSelected
        }
        pageIndex = index
        if (pageIndex == 0) {
            updateClock()
            homePage?.setSelected(homeSelected)
        }
        if (!animate || host == null || host?.width == 0) {
            showPageImmediate(index)
            return
        }
        animatePage(previous, index)
    }

    private fun showPageImmediate(index: Int) {
        val h = homePage ?: return
        val a = appsPage ?: return
        h.animate().cancel()
        a.animate().cancel()
        h.translationX = 0f
        a.translationX = 0f
        h.visibility = if (index == 0) View.VISIBLE else View.INVISIBLE
        a.visibility = if (index == 1) View.VISIBLE else View.INVISIBLE
    }

    private fun animatePage(from: Int, to: Int) {
        val h = homePage ?: return
        val a = appsPage ?: return
        val w = (host?.width ?: 0).toFloat()
        val forward = to > from
        h.animate().cancel()
        a.animate().cancel()

        if (forward) {
            a.translationX = w
            a.visibility = View.VISIBLE
        } else {
            h.translationX = -w
            h.visibility = View.VISIBLE
        }
        val duration = 220L
        h.animate()
            .translationX(if (forward) -w else 0f)
            .setDuration(duration)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .withEndAction {
                if (!forward) h.translationX = 0f
            }
            .start()
        a.animate()
            .translationX(if (forward) 0f else w)
            .setDuration(duration)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .withEndAction {
                if (forward) {
                    h.visibility = View.INVISIBLE
                    h.translationX = 0f
                } else {
                    a.visibility = View.INVISIBLE
                    a.translationX = 0f
                }
            }
            .start()
    }

    // ------------------------------------------------------------ selection ---

    private fun moveHome(delta: Int) {
        if (appMenuOpen) {
            moveAppMenu(delta)
            return
        }
        val count = repo.favoriteRows.size
        if (count == 0) return
        if (reorderMode) {
            repo.favoriteRows.getOrNull(homeSelected)?.packageName?.let { moveFavourite(it, delta) }
            return
        }
        val next = (homeSelected + delta) % count
        homeSelected = if (next < 0) next + count else next
        homePage?.setSelected(homeSelected)
    }

    private fun enterHome() {
        if (appMenuOpen) {
            activateAppMenu()
            return
        }
        if (reorderMode) {
            endReorder(commit = true)
            return
        }
        val rows = repo.favoriteRows
        if (rows.isEmpty()) return
        val index = homeSelected.coerceIn(0, rows.size - 1)
        launch(rows[index].packageName)
    }

    private fun launchOrApps(candidates: List<String>) {
        val app = repo.firstMatch(candidates)
        if (app == null) goToPage(1) else launch(app.packageName)
    }

    private fun launch(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        runCatching { startActivity(intent) }
            .onFailure { Log.w("TerminalLauncher", "could not launch $pkg", it) }
    }

    // ---------------------------------------------------------------- clock ---

    private fun updateClock() {
        val now = Calendar.getInstance()
        homePage?.setTime(String.format(Locale.US, "%02d:%02d", now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE)))
        homePage?.setDate(formatDate(now))
    }

    private fun formatDate(now: Calendar): String {
        val weekdays = arrayOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")
        val months = arrayOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
        // Calendar.SUNDAY is 1; the design's list starts on Monday.
        val weekday = weekdays[(now.get(Calendar.DAY_OF_WEEK) + 5) % 7]
        return "%s %02d %s %d".format(
            Locale.US,
            weekday,
            now.get(Calendar.DAY_OF_MONTH),
            months[now.get(Calendar.MONTH)],
            now.get(Calendar.YEAR),
        )
    }

    private fun readBattery(intent: Intent?) {
        intent ?: return
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        if (level < 0) return
        val pct = (level * 100 / scale).coerceIn(0, 100)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val nowCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        if (pct == batteryLevel && nowCharging == charging) return
        batteryLevel = pct
        charging = nowCharging
        homePage?.setBattery(pct, nowCharging)
    }

    // ----------------------------------------------------------------- apps ---

    private fun reloadApps(force: Boolean) {
        if (loadingApps || !repo.shouldReload(force)) return
        loadingApps = true
        executor.execute {
            val changed = try {
                repo.load()
            } catch (e: Exception) {
                Log.e("TerminalLauncher", "app load failed", e)
                false
            }
            handler.post {
                loadingApps = false
                if (isFinishing || isDestroyed) return@post
                applyApps(changed)
            }
        }
    }

    private fun applyApps(changed: Boolean) {
        val first = !uiLoaded
        uiLoaded = true
        homePage?.setFavorites(repo.favoriteRows)
        homeSelected = if (repo.favoriteRows.isEmpty()) 0 else homeSelected.coerceIn(0, repo.favoriteRows.size - 1)
        homePage?.setSelected(homeSelected)
        appsPage?.setApps(repo.apps, true)
        appsPage?.setSelection(appsSelected)
        if (!changed && !first) return
    }

    // --------------------------------------------------------------- style ---

    private fun applyStyle(id: String) {
        if (id == "paper") {
            prefs.light = true
        } else {
            prefs.light = false
            prefs.styleId = id
        }
        palette = Palette(prefs.light, TerminalStyle.byId(prefs.styleId))
        buildUi()
        reloadApps(force = false)
    }

    // ------------------------------------------------------------ app menu ---

    /**
     * The enter long-press. Launchers show an icon's shortcuts and app info on
     * a long press; this is the text-only equivalent. It is deliberately a
     * short, headerless strip: just the actions, with the pad driving it.
     */
    private fun showAppMenu(pkg: String, reorder: Boolean = false) {
        if (appMenuOpen || reorderMode) return
        val actions = ArrayList<Pair<String, () -> Unit>>()
        if (reorder) {
            actions += "reorder" to {
                closeAppMenu()
                startReorder(pkg)
            }
        }
        actions += "uninstall" to {
            closeAppMenu()
            uninstallApp(pkg)
        }
        actions += "app info" to {
            closeAppMenu()
            openAppInfo(pkg)
        }

        // The strip borrows the favourites card's recessed panel and text
        // style: a bare "> " cursor, bold accent for the selected row, no
        // highlight fill.
        val panel = TerminalPanel(this, palette).apply { isClickable = true }
        val rowsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpI(18f), dpI(14f), dpI(18f), dpI(12f))
        }
        panel.addView(rowsBox, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val rows = ArrayList<AppMenuRow>(actions.size)
        actions.forEachIndexed { index, entry ->
            val row = menuRow(entry.first) {
                appMenuIndex = index
                renderAppMenu()
                activateAppMenu()
            }
            rows += row
            rowsBox.addView(row.root, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        val title = TextView(this).apply {
            text = "press ⓘ button again to close"
            typeface = palette.typeface(this@MainActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx(palette, 10f))
            setTextColor(palette.bg)
            includeFontPadding = false
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpI(20f), 0, 0, 0)
            val r = dp(10f)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setColor(palette.fg)
            }
        }
        val stack = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        stack.addView(title, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dpI(22f)))
        stack.addView(panel, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val overlay = FrameLayout(this)
        overlay.addView(
            stack,
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
                leftMargin = dpI(16f)
                rightMargin = dpI(16f)
                bottomMargin = dpI(8f)
            },
        )
        host?.addView(overlay, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        appMenuOverlay = overlay
        appMenuRows = rows
        appMenuActions = actions.map { it.second }
        appMenuIndex = 0
        appsPage?.setMenuOpen(true)
        renderAppMenu()
    }

    /** The info key opens the menu; pressing it again (or Back) closes it. */
    private fun toggleAppMenu(pkg: String?, reorder: Boolean = false) {
        if (appMenuOpen) {
            closeAppMenu()
        } else {
            pkg?.let { showAppMenu(it, reorder) }
        }
    }

    private class AppMenuRow(val root: LinearLayout, val title: TextView, val label: String)

    private fun menuRow(label: String, onClick: () -> Unit): AppMenuRow {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setOnClickListener { onClick() }
        }
        // Same 16 sp at 1.6 line height as the favourites card, so the rows
        // breathe exactly like the terminal text.
        val rowHeight = (textPx(palette, 16f) * 1.6f).toInt()
        val title = TextView(this).apply {
            text = label
            typeface = palette.typeface(this@MainActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx(palette, 16f))
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        root.addView(title, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, rowHeight))
        return AppMenuRow(root, title, label)
    }

    /** "> " marks the row the arrows are on, bold accent, no fill. */
    private fun renderAppMenu() {
        if (!appMenuOpen) return
        appMenuRows.forEachIndexed { index, row ->
            val selected = index == appMenuIndex
            row.title.text = if (selected) "> ${row.label}" else "  ${row.label}"
            row.title.typeface = palette.typeface(this, bold = selected)
            row.title.setTextColor(if (selected) palette.accent else palette.fg)
            row.root.contentDescription = if (selected) "${row.label}, selected" else row.label
        }
    }

    private fun moveAppMenu(delta: Int) {
        if (!appMenuOpen) return
        val next = (appMenuIndex + delta).coerceIn(0, (appMenuActions.size - 1).coerceAtLeast(0))
        if (next == appMenuIndex) return
        appMenuIndex = next
        renderAppMenu()
    }

    private fun activateAppMenu() {
        if (!appMenuOpen) return
        appMenuActions.getOrNull(appMenuIndex)?.invoke()
    }

    private fun closeAppMenu() {
        val overlay = appMenuOverlay ?: return
        (overlay.parent as? ViewGroup)?.removeView(overlay)
        appMenuOverlay = null
        appMenuRows = emptyList()
        appMenuActions = emptyList()
        appMenuIndex = 0
        appsPage?.setMenuOpen(false)
    }

    /**
     * Swaps a favourite with its neighbour in the stored order and keeps the
     * home cursor on it, so repeated moves walk the app up or down the list.
     */
    private fun moveFavourite(pkg: String, delta: Int) {
        val rows = repo.favoriteRows
        val index = rows.indexOfFirst { it.packageName == pkg }
        if (index < 0) return
        val neighbour = rows.getOrNull(index + delta)?.packageName ?: return
        val order = repo.favorites.toMutableList()
        val a = order.indexOf(pkg)
        val b = order.indexOf(neighbour)
        if (a < 0 || b < 0) return
        order[a] = neighbour
        order[b] = pkg
        repo.setFavorites(order)
        homePage?.setFavorites(repo.favoriteRows)
        val moved = repo.favoriteRows.indexOfFirst { it.packageName == pkg }
        homeSelected = when {
            moved >= 0 -> moved
            repo.favoriteRows.isEmpty() -> 0
            else -> homeSelected.coerceIn(0, repo.favoriteRows.size - 1)
        }
        homePage?.setSelected(homeSelected)
    }

    /**
     * Reorder mode: the pad's up/down keys move the selected favourite itself
     * (auto-repeat still applies), `enter` confirms and back cancels.
     */
    private fun startReorder(pkg: String) {
        if (repo.favoriteRows.size < 2) return
        val index = repo.favoriteRows.indexOfFirst { it.packageName == pkg }
        if (index < 0) return
        reorderMode = true
        reorderPackage = pkg
        reorderSnapshot = repo.favorites
        homeSelected = index
        homePage?.setSelected(index)
        homePage?.setReorderMode(true)
    }

    private fun endReorder(commit: Boolean) {
        if (!reorderMode) return
        reorderMode = false
        homePage?.setReorderMode(false)
        if (!commit) {
            reorderSnapshot?.let { saved ->
                repo.setFavorites(saved)
                homePage?.setFavorites(repo.favoriteRows)
                val restored = repo.favoriteRows.indexOfFirst { it.packageName == reorderPackage }
                homeSelected = when {
                    restored >= 0 -> restored
                    repo.favoriteRows.isEmpty() -> 0
                    else -> homeSelected.coerceIn(0, repo.favoriteRows.size - 1)
                }
                homePage?.setSelected(homeSelected)
            }
        }
        reorderSnapshot = null
        reorderPackage = null
    }

    /** Opens the system uninstall confirmation, then reloads the app list. */
    private fun uninstallApp(pkg: String) {
        refreshAppsOnResume = true
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }
            .onFailure { Log.w("TerminalLauncher", "could not uninstall $pkg", it) }
    }

    private fun openAppInfo(pkg: String) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", pkg, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }
            .onFailure { Log.w("TerminalLauncher", "could not open app info for $pkg", it) }
    }

    // ------------------------------------------------------------- settings ---

    private fun showSettings() {
        closeAppMenu()
        endReorder(commit = true)
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val content = buildSettingsContent(dialog)
        dialog.setContentView(content)
        dialog.setCanceledOnTouchOutside(true)
        val window = dialog.window ?: return
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.setLayout(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        window.setGravity(Gravity.BOTTOM)
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0.45f)
        dialog.show()
        window.setLayout(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        window.insetsController?.hide(WindowInsets.Type.statusBars())
    }

    private fun buildSettingsContent(dialog: Dialog): View {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpI(28f), dpI(16f), dpI(28f), dpI(20f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(4f)
                setColor(palette.surface)
            }
        }

        val handle = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(2f)
                setColor(palette.line)
            }
        }
        content.addView(handle, LinearLayout.LayoutParams(dpI(36f), dpI(3f)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        content.addView(View(this), LinearLayout.LayoutParams(1, dpI(26f)))

        content.addView(labelView("style", palette.muted, 11f, letterSpacing = 0.18f))
        content.addView(View(this), LinearLayout.LayoutParams(1, dpI(12f)))

        val currentId = if (palette.light) "paper" else palette.style.id
        val rows = listOf(
            listOf("green", "amber", "dos"),
            listOf("solarized", "ubuntu", "paper"),
        )
        for (row in rows) {
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
            }
            for ((i, id) in row.withIndex()) {
                if (i > 0) line.addView(View(this), LinearLayout.LayoutParams(dpI(8f), 1))
                line.addView(
                    choiceView(id, id == currentId) {
                        dialog.dismiss()
                        applyStyle(id)
                    },
                    LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f),
                )
            }
            content.addView(line, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            if (row !== rows.last()) content.addView(View(this), LinearLayout.LayoutParams(1, dpI(8f)))
        }

        content.addView(View(this), LinearLayout.LayoutParams(1, dpI(28f)))
        content.addView(sheetRow("lock screen wallpaper", "set ›") {
            dialog.dismiss()
            setTerminalWallpaper(palette.bg, palette.crt)
        })
        content.addView(sheetRow("edit favourites", "${repo.favorites.size} ›") {
            dialog.dismiss()
            showFavoritesEditor()
        })
        content.addView(sheetRow("set as home app", "›") {
            dialog.dismiss()
            openHomeSettings()
        })
        content.addView(View(this), LinearLayout.LayoutParams(1, dpI(18f)))
        content.addView(labelView("tty_ launcher", palette.muted, 11f, letterSpacing = 0.055f))
        return content
    }

    private fun labelView(text: String, color: Int, sp: Float, letterSpacing: Float = 0f): TextView =
        TextView(this).apply {
            this.text = text
            setTextColor(color)
            typeface = palette.typeface(this@MainActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx(palette, sp))
            this.letterSpacing = letterSpacing
            includeFontPadding = false
        }

    private fun choiceView(id: String, selected: Boolean, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = id
            gravity = Gravity.CENTER
            setPadding(dpI(8f), dpI(9f), dpI(8f), dpI(9f))
            setTextColor(if (selected) palette.fg else palette.muted)
            typeface = palette.typeface(this@MainActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx(palette, 13f))
            letterSpacing = 0.03f
            includeFontPadding = false
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(2f)
                setColor(
                    if (selected) {
                        Palette.withAlpha(palette.accent, 0.18f)
                    } else {
                        Palette.withAlpha(palette.fg, 0.06f)
                    },
                )
            }
            isClickable = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            contentDescription = if (selected) "$id preset, selected" else "$id preset"
            setOnClickListener { onClick() }
        }

    private fun sheetRow(label: String, trailing: String, onClick: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dpI(13f), 0, dpI(13f))
            isClickable = true
            setOnClickListener { onClick() }
        }
        val title = TextView(this).apply {
            text = label
            setTextColor(palette.fg)
            typeface = palette.typeface(this@MainActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx(palette, 17f))
            includeFontPadding = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val end = TextView(this).apply {
            text = trailing
            setTextColor(palette.muted)
            typeface = palette.typeface(this@MainActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx(palette, 15f))
            includeFontPadding = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        row.addView(title, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        row.addView(end, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        row.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        row.contentDescription = "$label, $trailing"
        return row
    }

    // ------------------------------------------------------- favourites editor ---

    private var favoritesOverlay: View? = null
    private var favoritesSelected: LinkedHashSet<String>? = null

    /**
     * The favourites editor is an in-window overlay rather than a Dialog.
     * Android positions dialog sub-windows below the status-bar inset even when
     * the bar is hidden, which left a dead band above the title. A child of the
     * already full-screen page host starts at the real top edge, keeps the
     * scanline overlay above it, and needs no second window or dim layer.
     */
    private fun showFavoritesEditor() {
        if (favoritesOverlay != null) return
        val p = palette
        val selected = LinkedHashSet(repo.favorites)
        favoritesSelected = selected

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
        }

        val bar = FrameLayout(this)
        val back = TextView(this).apply {
            text = "[<]"
            typeface = p.typeface(this@MainActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx(p, 15f))
            setTextColor(p.fg)
            includeFontPadding = false
            setPadding(dpI(20f), 0, 0, 0)
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            setOnClickListener { closeFavorites(save = true) }
        }
        bar.addView(back, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, Gravity.START))

        val title = TextView(this).apply {
            text = "favourites"
            typeface = p.typeface(this@MainActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx(p, 13f))
            setTextColor(p.muted)
            letterSpacing = 0.06f
            includeFontPadding = false
            gravity = Gravity.CENTER
        }
        bar.addView(title, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        val done = TextView(this).apply {
            text = "done"
            typeface = p.typeface(this@MainActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx(p, 14f))
            setTextColor(p.fg)
            includeFontPadding = false
            setPadding(0, 0, dpI(20f), 0)
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            setOnClickListener { closeFavorites(save = true) }
        }
        bar.addView(done, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, Gravity.END))

        val list = ListView(this).apply {
            divider = null
            dividerHeight = 0
            selector = ColorDrawable(Color.TRANSPARENT)
            cacheColorHint = Color.TRANSPARENT
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setPadding(dpI(30f), dpI(8f), dpI(30f), dpI(8f))
            clipToPadding = false
            adapter = FavoritesAdapter(this@MainActivity, p, repo.apps, selected)
        }

        column.addView(bar, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dpI(64f)))
        column.addView(list, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        val pageHost = host ?: return
        pageHost.addView(column, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        favoritesOverlay = column
    }

    private fun closeFavorites(save: Boolean) {
        val overlay = favoritesOverlay ?: return
        val selected = favoritesSelected
        if (save && selected != null) {
            repo.setFavorites(selected.toList())
            homePage?.setFavorites(repo.favoriteRows)
            homeSelected = if (repo.favoriteRows.isEmpty()) {
                0
            } else {
                homeSelected.coerceIn(0, repo.favoriteRows.size - 1)
            }
            homePage?.setSelected(homeSelected)
        }
        host?.removeView(overlay)
        favoritesOverlay = null
        favoritesSelected = null
    }

    private inner class FavoritesAdapter(
        private val context: Context,
        private val p: Palette,
        private val apps: List<AppEntry>,
        private val selected: LinkedHashSet<String>,
    ) : BaseAdapter() {
        override fun getCount(): Int = apps.size
        override fun getItem(position: Int): Any = apps[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val holder: Holder
            val row: LinearLayout
            if (convertView == null) {
                row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dpI(11f), 0, dpI(11f))
                    isClickable = true
                }
                val label = TextView(context).apply {
                    typeface = p.typeface(context)
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx(p, 18f))
                    includeFontPadding = false
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
                val dot = View(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(p.fg)
                    }
                    visibility = View.GONE
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
                row.addView(label, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
                row.addView(dot, LinearLayout.LayoutParams(dpI(5f), dpI(5f)).apply { gravity = Gravity.CENTER_VERTICAL })
                holder = Holder(label, dot)
                row.tag = holder
            } else {
                row = convertView as LinearLayout
                holder = row.tag as Holder
            }
            val app = apps[position]
            val isSelected = selected.contains(app.packageName)
            holder.label.text = app.label.lowercase()
            holder.label.setTextColor(if (isSelected) p.fg else p.muted)
            holder.dot.visibility = if (isSelected) View.VISIBLE else View.GONE
            row.contentDescription = if (isSelected) "${app.label.lowercase()}, favourite" else app.label.lowercase()
            row.setOnClickListener {
                if (!selected.remove(app.packageName)) selected.add(app.packageName)
                notifyDataSetChanged()
            }
            return row
        }

        private inner class Holder(val label: TextView, val dot: View)
    }

    // -------------------------------------------------------------- wallpaper ---

    private fun setTerminalWallpaper(bg: Int, scanlines: Boolean) {
        executor.execute {
            var bitmap: Bitmap? = null
            try {
                val metrics = resources.displayMetrics
                val width = metrics.widthPixels
                val height = metrics.heightPixels
                bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(bg)
                if (scanlines) {
                    val scan = Paint().apply { color = Color.argb(20, 0, 0, 0) }
                    var y = 0f
                    while (y < height) {
                        canvas.drawLine(0f, y, width.toFloat(), y, scan)
                        y += 3f
                    }
                }
                val wm = WallpaperManager.getInstance(applicationContext)
                wm.setBitmap(bitmap, null, false, WallpaperManager.FLAG_SYSTEM)
                wm.setBitmap(bitmap, null, false, WallpaperManager.FLAG_LOCK)
                handler.post {
                    if (!isFinishing) Toast.makeText(this, "lock screen wallpaper set", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Log.e("TerminalWallpaper", "wallpaper failed", e)
            } finally {
                bitmap?.recycle()
            }
        }
    }

    private fun openHomeSettings() {
        val intents = listOf(
            Intent(android.provider.Settings.ACTION_HOME_SETTINGS),
            Intent(android.provider.Settings.ACTION_SETTINGS),
        )
        for (intent in intents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startActivity(intent)
                return
            } catch (_: Exception) {
                // try the next, more general action
            }
        }
    }
}
