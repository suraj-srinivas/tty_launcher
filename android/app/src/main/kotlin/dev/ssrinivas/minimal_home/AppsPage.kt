package dev.ssrinivas.minimal_home

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Screen 2: rounded search box, alphabetical app list in the terminal card, and
 * the pad plus settings key on the right. Touch scrolling is allowed here and
 * the cursor follows the row nearest the middle of the card.
 */
class AppsPage(
    context: Context,
    private val palette: Palette,
    private val onLaunch: (String) -> Unit,
    private val onMenu: () -> Unit,
    private val onMenuMove: (Int) -> Unit,
    private val onMenuEnter: () -> Unit,
    private val onSettings: () -> Unit,
) : FrameLayout(context) {

    private val searchBox = LinearLayout(context)
    private val search = EditText(context)
    private val clear = TextView(context)
    private val clearWrap = FrameLayout(context)
    private val list = ListView(context)
    private val empty = TextView(context)
    private val rightColumn = LinearLayout(context)
    private lateinit var bottomKeys: LinearLayout
    private val adapter = AppsAdapter()

    private var apps: List<AppEntry> = emptyList()
    private var filtered: List<AppEntry> = emptyList()
    private var display: List<DisplayRow> = emptyList()
    private var loaded = false
    private var query = ""
    private var selected = 0
    private var menuOpen = false
    private var suppressSyncUntil = 0L
    private var lastSync = 0L
    private var scrollState = AbsListView.OnScrollListener.SCROLL_STATE_IDLE

    private val rowHeightPx = (context.textPx(palette, 16f) * 1.6f).roundToInt()

    private sealed class DisplayRow {
        data class Header(val letter: String, val first: Boolean) : DisplayRow()
        data class App(val index: Int) : DisplayRow()
    }

    init {
        setBackgroundColor(palette.bg)

        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        column.setPadding(context.dpI(16f), 0, context.dpI(16f), context.dpI(8f))
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        column.addView(View(context), LinearLayout.LayoutParams(1, context.dpI(20f)))

        // Search box: the whole rounded box is a tap target, not just the field.
        searchBox.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dpI(16f), 0, context.dpI(16f), 0)
            background = searchDrawable(context, palette, false)
            isClickable = true
            setOnClickListener {
                search.requestFocus()
                showKeyboard()
            }
        }
        val prompt = TextView(context).apply {
            text = "${palette.prompt} "
            typeface = palette.typeface(context)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, context.textPx(palette, 17f))
            setTextColor(palette.accent)
            includeFontPadding = false
            gravity = Gravity.CENTER_VERTICAL
        }
        searchBox.addView(prompt, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
            gravity = Gravity.CENTER_VERTICAL
        })

        search.apply {
            typeface = palette.typeface(context)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, context.textPx(palette, 17f))
            setTextColor(palette.fg)
            setHintTextColor(palette.muted)
            hint = "search apps"
            background = null
            setPadding(0, 0, 0, 0)
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            imeOptions = EditorInfo.IME_ACTION_DONE
            includeFontPadding = false
            gravity = Gravity.CENTER_VERTICAL
            // The search field is the only place with a blinking cursor; style
            // it as an accent block like the Flutter build.
            textCursorDrawable = GradientDrawable().apply {
                setColor(palette.accent)
                setSize(context.dpI(9f), context.dpI(20f))
            }
            setOnFocusChangeListener { _, focused ->
                searchBox.background = searchDrawable(context, palette, focused)
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    val value = s?.toString().orEmpty()
                    if (value == query) return
                    applyQuery(value)
                }
            })
        }
        searchBox.addView(search, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        clear.apply {
            text = "x"
            gravity = Gravity.CENTER
            typeface = palette.typeface(context)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, context.textPx(palette, 22f))
            setTextColor(palette.muted)
            includeFontPadding = false
            contentDescription = "clear search"
            isClickable = true
            setOnClickListener {
                search.setText("")
                search.requestFocus()
            }
        }
        clearWrap.apply {
            addView(clear, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            visibility = GONE
            isClickable = false
        }
        searchBox.addView(clearWrap, LinearLayout.LayoutParams(context.dpI(48f), context.dpI(48f)))

        column.addView(
            searchBox,
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, context.dpI(64f)),
        )
        column.addView(View(context), LinearLayout.LayoutParams(1, context.dpI(14f)))

        // Card + right column share a bottom edge; the pad column is bottom-aligned.
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        val card = TerminalPanel(context, palette)
        card.addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        card.addView(empty, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        list.apply {
            divider = null
            dividerHeight = 0
            selector = android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)
            cacheColorHint = android.graphics.Color.TRANSPARENT
            isVerticalScrollBarEnabled = false
            overScrollMode = OVER_SCROLL_NEVER
            clipToPadding = false
            setPadding(context.dpI(18f), context.dpI(14f), context.dpI(18f), context.dpI(12f))
            adapter = this@AppsPage.adapter
            emptyView = empty
            setOnTouchListener { _, event ->
                if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) hideKeyboard()
                false
            }
            setOnScrollListener(object : AbsListView.OnScrollListener {
                override fun onScrollStateChanged(view: AbsListView, state: Int) {
                    scrollState = state
                    if (state == AbsListView.OnScrollListener.SCROLL_STATE_IDLE) syncSelectionToCenter()
                }

                override fun onScroll(
                    view: AbsListView,
                    firstVisibleItem: Int,
                    visibleItemCount: Int,
                    totalItemCount: Int,
                ) {
                    if (scrollState != AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL) return
                    val now = SystemClock.uptimeMillis()
                    if (now - lastSync < 60) return
                    lastSync = now
                    syncSelectionToCenter()
                }
            })
        }
        empty.apply {
            typeface = palette.typeface(context)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, context.textPx(palette, 16f))
            setTextColor(palette.muted)
            text = ""
            setPadding(context.dpI(18f), context.dpI(14f), context.dpI(18f), context.dpI(12f))
        }

        content.addView(card, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        content.addView(View(context), LinearLayout.LayoutParams(context.dpI(12f), 1))

        rightColumn.apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        }
        val pad = navPad(
            context,
            palette,
            keyWidthDp = 62f,
            keyHeightDp = 60f,
            iconSizeDp = 26f,
            gapDp = 12f,
            emphasizeEnter = true,
            onUp = {
                hideKeyboard()
                if (menuOpen) onMenuMove(-1) else moveSelection(-1)
            },
            onEnter = {
                hideKeyboard()
                if (menuOpen) onMenuEnter() else enterSelection()
            },
            onDown = {
                hideKeyboard()
                if (menuOpen) onMenuMove(1) else moveSelection(1)
            },
        )
        rightColumn.addView(pad, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        rightColumn.addView(View(context), LinearLayout.LayoutParams(1, 0, 1f))

        // The info key sits just above the config key at the bottom.
        bottomKeys = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val infoKey = keycap(
            context, palette, Glyph.INFO, 62f, 60f, 26f,
            actOnRelease = true, description = "app options",
        ) {
            hideKeyboard()
            onMenu()
        }
        bottomKeys.addView(infoKey)
        bottomKeys.addView(View(context), LinearLayout.LayoutParams(1, context.dpI(12f)))
        val settingsKey = keycap(context, palette, Glyph.SETTINGS, 62f, 60f, 26f) {
            hideKeyboard()
            onSettings()
        }
        bottomKeys.addView(settingsKey)
        rightColumn.addView(bottomKeys)
        content.addView(rightColumn, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))

        column.addView(content, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        column.addView(View(context), LinearLayout.LayoutParams(1, context.dpI(8f)))
    }

    // ------------------------------------------------------------- content ---

    fun setApps(apps: List<AppEntry>, loaded: Boolean) {
        this.apps = apps
        this.loaded = loaded
        if (query.isNotEmpty()) {
            this.filtered = apps.filter { it.search.contains(query.trim().lowercase()) }
        } else {
            this.filtered = apps
        }
        rebuildDisplay()
        selected = selected.coerceIn(0, (filtered.size - 1).coerceAtLeast(0))
        adapter.selected = selected
        adapter.notifyDataSetChanged()
        empty.text = if (!loaded) "" else "no matches"
    }

    fun selection(): Int = selected

    fun setSelection(index: Int) {
        if (filtered.isEmpty()) {
            selected = 0
        } else {
            selected = index.coerceIn(0, filtered.size - 1)
        }
        adapter.selected = selected
        adapter.notifyDataSetChanged()
    }

    /** While the enter long-press menu is open the pad navigates its rows. */
    fun setMenuOpen(open: Boolean) {
        menuOpen = open
    }

    fun setPadLift(liftPx: Float) {
        // The arrows sit under the search box and are never covered by the
        // keyboard; only the info/settings pair needs to clear the IME.
        if (::bottomKeys.isInitialized) bottomKeys.translationY = -liftPx
    }

    /**
     * Bring the selected app back into view after the page has been rebuilt for
     * a preset change. Normal page switches keep the ListView's own scroll.
     */
    fun revealSelection() {
        val target = selected
        post {
            if (filtered.isEmpty()) return@post
            val position = display.indexOfFirst { it is DisplayRow.App && it.index == target }
            if (position < 0) return@post
            val offset = (list.height * 0.4f - rowHeightPx / 2f).roundToInt().coerceAtLeast(0)
            list.setSelectionFromTop(position, offset)
        }
    }

    /** Clear a stale search and drop the keyboard when this page is left. */
    fun resetSearch() {
        hideKeyboard()
        // Only an active filter is cleared; a quiet page keeps its cursor and
        // scroll, so switching screens does not jump the list.
        if (search.text.isNotEmpty()) search.setText("")
    }

    fun hideKeyboard() {
        search.clearFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(search.windowToken, 0)
    }

    private fun showKeyboard() {
        post {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(search, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun applyQuery(value: String) {
        query = value
        val needle = value.trim().lowercase()
        filtered = if (needle.isEmpty()) apps else apps.filter { it.search.contains(needle) }
        selected = 0
        clearWrap.visibility = if (value.isEmpty()) GONE else VISIBLE
        rebuildDisplay()
        adapter.selected = 0
        adapter.notifyDataSetChanged()
        suppressSyncUntil = SystemClock.uptimeMillis() + 300
        list.setSelection(0)
        empty.text = if (!loaded) "" else "no matches"
    }

    private fun rebuildDisplay() {
        val rows = ArrayList<DisplayRow>(filtered.size + 20)
        var previous = ""
        for (i in filtered.indices) {
            val label = filtered[i].label
            val letter = label.firstOrNull()?.lowercase() ?: ""
            if (i == 0 || letter != previous) {
                rows.add(DisplayRow.Header(letter, i == 0))
            }
            previous = letter
            rows.add(DisplayRow.App(i))
        }
        display = rows
    }

    private fun moveSelection(delta: Int) {
        if (filtered.isEmpty()) return
        val current = selected.coerceIn(0, filtered.size - 1)
        val raw = current + delta
        val wrapped = raw < 0 || raw >= filtered.size
        val target = ((raw % filtered.size) + filtered.size) % filtered.size
        selected = target
        adapter.selected = target
        adapter.notifyDataSetChanged()
        suppressSyncUntil = SystemClock.uptimeMillis() + 800
        scrollToSelected(target, wrapped)
    }

    private fun scrollToSelected(target: Int, wrapped: Boolean) {
        val position = display.indexOfFirst { it is DisplayRow.App && it.index == target }
        if (position < 0) return
        val offset = if (target == 0) 0 else (list.height * 0.4f - rowHeightPx / 2f).roundToInt().coerceAtLeast(0)
        if (wrapped) list.setSelectionFromTop(position, offset)
        else list.smoothScrollToPositionFromTop(position, offset, 160)
    }

    /** Package under the cursor, for the enter long-press menu. */
    fun selectedPackage(): String? {
        if (filtered.isEmpty()) return null
        return filtered[selected.coerceIn(0, filtered.size - 1)].packageName
    }

    private fun enterSelection() {
        if (filtered.isEmpty()) return
        val index = selected.coerceIn(0, filtered.size - 1)
        onLaunch(filtered[index].packageName)
    }

    /** Cursor follows touch scrolling: snap to the row nearest the card centre. */
    private fun syncSelectionToCenter() {
        if (!loaded || filtered.isEmpty()) return
        if (SystemClock.uptimeMillis() < suppressSyncUntil) return
        val target = list.height / 2f
        var bestIndex = -1
        var bestDistance = Float.MAX_VALUE
        for (i in 0 until list.childCount) {
            val child = list.getChildAt(i) ?: continue
            val position = list.firstVisiblePosition + i
            val row = display.getOrNull(position) as? DisplayRow.App ?: continue
            val center = child.top + child.height / 2f
            val distance = kotlin.math.abs(center - target)
            if (distance < bestDistance) {
                bestDistance = distance
                bestIndex = row.index
            }
        }
        if (bestIndex >= 0 && bestIndex != selected) {
            selected = bestIndex
            adapter.selected = bestIndex
            adapter.notifyDataSetChanged()
        }
    }

    // ------------------------------------------------------------- adapter ---

    private inner class AppsAdapter : BaseAdapter() {
        var selected = 0

        override fun getCount(): Int = display.size

        override fun getItem(position: Int): Any = display[position]

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getViewTypeCount(): Int = 2

        override fun getItemViewType(position: Int): Int =
            if (display[position] is DisplayRow.Header) 0 else 1

        override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
            val row = display[position]
            return when (row) {
                is DisplayRow.Header -> {
                    (convertView as? TextView ?: TextView(context).apply {
                        typeface = palette.typeface(context)
                        setTextSize(TypedValue.COMPLEX_UNIT_PX, context.textPx(palette, 11f))
                        setTextColor(palette.muted)
                        letterSpacing = 0.1f
                        includeFontPadding = false
                    }).apply {
                        layoutParams = AbsListView.LayoutParams(
                            AbsListView.LayoutParams.MATCH_PARENT,
                            AbsListView.LayoutParams.WRAP_CONTENT,
                        )
                        setPadding(0, if (row.first) 0 else context.dpI(16f), 0, context.dpI(4f))
                        text = "[${row.letter}]"
                        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
                        contentDescription = "section ${row.letter}"
                    }
                }
                is DisplayRow.App -> {
                    val app = filtered[row.index]
                    val isSelected = row.index == selected
                    (convertView as? TextView ?: TextView(context).apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_PX, context.textPx(palette, 16f))
                        includeFontPadding = false
                        isSingleLine = true
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, 0, 0, 0)
                    }).apply {
                        layoutParams = AbsListView.LayoutParams(AbsListView.LayoutParams.MATCH_PARENT, rowHeightPx)
                        val shown = palette.label(app.label)
                        text = if (isSelected) "> $shown" else "  $shown"
                        setTextColor(if (isSelected) palette.accent else palette.fg)
                        typeface = palette.typeface(context, bold = isSelected)
                        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
                        contentDescription = if (isSelected) "app $shown, selected" else "app $shown"
                    }
                }
            }
        }
    }
}
