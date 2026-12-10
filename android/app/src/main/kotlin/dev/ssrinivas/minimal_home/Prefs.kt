package dev.ssrinivas.minimal_home

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ObjectInputStream

/**
 * Reads and writes the exact store the Flutter build used, so installing the
 * native APK over the old one keeps the preset, favourites and label overrides.
 *
 * `shared_preferences` (legacy API) uses the `FlutterSharedPreferences` file,
 * prefixes every key with `flutter.`, and stores string lists as
 * `LIST_PREFIX + "!" + json` (older builds used Java serialization after the
 * plain LIST_PREFIX). Both encodings are accepted here.
 */
class FlutterPrefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("FlutterSharedPreferences", Context.MODE_PRIVATE)

    private fun key(name: String) = "flutter.$name"

    fun bool(name: String, fallback: Boolean = false): Boolean =
        sp.getBoolean(key(name), fallback)

    fun string(name: String): String? = sp.getString(key(name), null)

    fun int(name: String, fallback: Int): Int {
        val raw = sp.all[key(name)] ?: return fallback
        return when (raw) {
            is Int -> raw
            is Long -> raw.toInt()
            is Float -> raw.toInt()
            is Double -> raw.toInt()
            is String -> raw.toIntOrNull() ?: fallback
            else -> fallback
        }
    }

    fun putBool(name: String, value: Boolean) {
        sp.edit().putBoolean(key(name), value).apply()
    }

    fun putString(name: String, value: String) {
        sp.edit().putString(key(name), value).apply()
    }

    fun putInt(name: String, value: Int) {
        sp.edit().putLong(key(name), value.toLong()).apply()
    }

    var light: Boolean
        get() = bool("light")
        set(value) = putBool("light", value)

    var styleId: String?
        get() = string("terminal_style")
        set(value) {
            if (value == null) sp.edit().remove(key("terminal_style")).apply()
            else putString("terminal_style", value)
        }

    var favoritesSeed: Int
        get() = int("favorites_seed", 0)
        set(value) = putInt("favorites_seed", value)

    var favorites: MutableList<String>
        get() = decodeStringList(sp.all[key("favorites")])
        set(value) = putString("favorites", encodeStringList(value))

    var labelOverrides: MutableMap<String, String>
        get() {
            val raw = string("label_overrides") ?: return mutableMapOf()
            return runCatching {
                val obj = JSONObject(raw)
                val map = LinkedHashMap<String, String>()
                obj.keys().forEach { k -> map[k] = obj.optString(k) }
                map
            }.getOrDefault(mutableMapOf())
        }
        set(value) = putString("label_overrides", JSONObject(value as Map<*, *>).toString())

    companion object {
        const val LIST_PREFIX = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBhIGxpc3Qu"
        const val JSON_LIST_PREFIX = "$LIST_PREFIX!"

        fun encodeStringList(value: List<String>): String {
            val array = JSONArray()
            value.forEach { array.put(it) }
            return JSON_LIST_PREFIX + array
        }

        fun decodeStringList(raw: Any?): MutableList<String> {
            val result = mutableListOf<String>()
            when (raw) {
                null -> return result
                is Set<*> -> raw.forEach { if (it is String) result.add(it) }
                is String -> {
                    when {
                        raw.startsWith(JSON_LIST_PREFIX) -> {
                            runCatching {
                                val array = JSONArray(raw.substring(JSON_LIST_PREFIX.length))
                                for (i in 0 until array.length()) result.add(array.optString(i))
                            }
                        }
                        raw.startsWith(LIST_PREFIX) -> {
                            runCatching { decodeSerialized(raw.substring(LIST_PREFIX.length)).forEach { result.add(it) } }
                                .onFailure {
                                    runCatching {
                                        val array = JSONArray(raw)
                                        for (i in 0 until array.length()) result.add(array.optString(i))
                                    }
                                }
                        }
                        else -> runCatching {
                            val array = JSONArray(raw)
                            for (i in 0 until array.length()) result.add(array.optString(i))
                        }
                    }
                }
            }
            return result
        }

        private fun decodeSerialized(encoded: String): List<String> {
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            ObjectInputStream(ByteArrayInputStream(bytes)).use { stream ->
                val value = stream.readObject()
                return if (value is List<*>) value.filterIsInstance<String>() else emptyList()
            }
        }
    }
}
