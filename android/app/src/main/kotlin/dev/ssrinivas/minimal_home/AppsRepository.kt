package dev.ssrinivas.minimal_home

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONObject

data class AppEntry(val packageName: String, val label: String) {
    /** Lower-cased label, computed once for sorting and live search. */
    val search: String = label.lowercase()
}

data class FavoriteRow(val packageName: String, val label: String)

/**
 * The installed-app list and favourites ordering. One instance lives for the
 * Activity; a reload is a package query plus a sort, not UI work.
 *
 * Sorting, label dedupe and favourite seeding match the Flutter build exactly,
 * so the home card does not change when the native build is installed.
 */
class AppsRepository(context: Context, private val prefs: FlutterPrefs) {
    private val pm: PackageManager = context.packageManager
    private val selfPackage: String = context.packageName

    @Volatile
    var apps: List<AppEntry> = emptyList()
        private set

    @Volatile
    var byPackage: Map<String, AppEntry> = emptyMap()
        private set

    @Volatile
    var favorites: List<String> = emptyList()
        private set

    @Volatile
    var favoriteRows: List<FavoriteRow> = emptyList()
        private set

    @Volatile
    var lastLoadMs: Long = 0L
        private set

    private val overrides: MutableMap<String, String> = loadOverrides()

    init {
        favorites = prefs.favorites.toList()
    }

    fun shouldReload(force: Boolean = false): Boolean {
        if (force) return true
        return System.currentTimeMillis() - lastLoadMs >= 15_000
    }

    /**
     * Query installed launchers and reconcile favourites. Returns true when the
     * visible app list or the favourite order changed, so the caller can skip a
     * UI update.
     */
    fun load(): Boolean {
        val raw = queryApps()
        val mapped = raw.map { (pkg, label) -> AppEntry(pkg, overrides[pkg] ?: label) }
            .sortedWith(compareBy({ it.search }, { it.packageName }))

        val unique = ArrayList<AppEntry>(mapped.size)
        val seenLabels = HashSet<String>(mapped.size)
        for (app in mapped) {
            if (seenLabels.add(app.label)) unique.add(app)
        }

        val localByPackage = HashMap<String, AppEntry>(unique.size)
        unique.forEach { localByPackage[it.packageName] = it }

        val seenFavoriteLabels = HashSet<String>()
        val cleaned = ArrayList<String>()
        for (pkg in favorites) {
            val app = localByPackage[pkg] ?: continue
            if (!seenFavoriteLabels.add(app.label)) continue
            cleaned.add(pkg)
        }

        val seeded = seedFavorites.filter { localByPackage.containsKey(it) }
        val seedVersion = prefs.favoritesSeed
        val nextFavorites = if (seedVersion < 2 && seeded.isNotEmpty()) {
            seeded
        } else {
            cleaned.ifEmpty { defaultFavorites(unique, localByPackage) }
        }
        val nextRows = rowsFor(localByPackage, nextFavorites)

        val appsChanged = !sameApps(unique, apps)
        val favoritesChanged = !sameStrings(nextFavorites, favorites)
        apps = unique
        byPackage = localByPackage
        favorites = nextFavorites
        favoriteRows = nextRows
        lastLoadMs = System.currentTimeMillis()

        if (favoritesChanged) prefs.favorites = nextFavorites.toMutableList()
        if (seedVersion < 2) prefs.favoritesSeed = 2
        return appsChanged || favoritesChanged
    }

    fun firstMatch(packages: List<String>): AppEntry? =
        packages.firstNotNullOfOrNull { byPackage[it] }

    /** Persist an order chosen in the favourites editor and rebuild its rows. */
    fun setFavorites(newFavorites: List<String>) {
        favorites = newFavorites
        favoriteRows = rowsFor(byPackage, newFavorites)
        prefs.favorites = newFavorites.toMutableList()
    }

    private fun queryApps(): List<Pair<String, String>> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        val seen = HashSet<String>(infos.size)
        val result = ArrayList<Pair<String, String>>(infos.size)
        for (info in infos) {
            val pkg = info.activityInfo.packageName
            if (pkg == selfPackage) continue
            if (!seen.add(pkg)) continue
            val label = info.loadLabel(pm).toString().trim()
            if (label.isEmpty()) continue
            result.add(pkg to label)
        }
        return result
    }

    private fun rowsFor(byPackage: Map<String, AppEntry>, favorites: List<String>): List<FavoriteRow> {
        val rows = ArrayList<FavoriteRow>(favorites.size)
        val seenLabels = HashSet<String>()
        for (pkg in favorites) {
            val app = byPackage[pkg] ?: continue
            if (!seenLabels.add(app.label)) continue
            rows.add(FavoriteRow(pkg, app.label))
        }
        return rows
    }

    private fun defaultFavorites(apps: List<AppEntry>, byPackage: Map<String, AppEntry>): List<String> {
        val labels = HashSet<String>()
        val picks = ArrayList<String>()
        for (candidate in defaultFavoriteCandidates) {
            if (picks.size >= 4) break
            val app = byPackage[candidate] ?: continue
            if (!labels.add(app.label)) continue
            picks.add(candidate)
        }
        for (app in apps) {
            if (picks.size >= 3) break
            if (app.packageName in dialerPackages) continue
            if (app.packageName in cameraPackages) continue
            if (!labels.add(app.label)) continue
            picks.add(app.packageName)
        }
        return picks
    }

    private fun loadOverrides(): MutableMap<String, String> {
        val raw = prefs.string("label_overrides")
        if (raw != null) {
            runCatching {
                val obj = JSONObject(raw)
                val map = LinkedHashMap<String, String>()
                obj.keys().forEach { key -> map[key] = obj.optString(key) }
                return map
            }
        }
        // The reference theme renames Chatbox to CloudAI.
        val seeded = linkedMapOf("xyz.chatboxapp.chatbox" to "CloudAI")
        prefs.putString("label_overrides", JSONObject(seeded as Map<*, *>).toString())
        return seeded
    }

    private fun sameApps(a: List<AppEntry>, b: List<AppEntry>): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) {
            if (a[i].packageName != b[i].packageName || a[i].label != b[i].label) return false
        }
        return true
    }

    private fun sameStrings(a: List<String>, b: List<String>): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) if (a[i] != b[i]) return false
        return true
    }

    companion object {
        val dialerPackages = listOf(
            "com.samsung.android.dialer",
            "com.google.android.dialer",
            "com.android.dialer",
            "com.oneplus.dialer",
        )

        val cameraPackages = listOf(
            "com.sec.android.app.camera",
            "com.google.android.GoogleCamera",
            "com.android.camera2",
            "com.android.camera",
        )

        val seedFavorites = listOf(
            "com.google.android.calendar",
            "com.whatsapp",
            "com.google.android.apps.maps",
            "com.google.android.gm",
            "com.spotify.music",
            "com.google.android.apps.bard",
            "com.anthropic.claude",
            "xyz.chatboxapp.chatbox",
        )

        val defaultFavoriteCandidates = listOf(
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            "com.android.chrome",
            "com.google.android.apps.maps",
            "com.sec.android.app.sbrowser",
            "com.google.android.calendar",
            "com.samsung.android.calendar",
        )
    }
}
