package dev.ssrinivas.minimal_home

import android.app.WallpaperManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

/**
 * Thin bridge for the minimalist home screen. No icons are ever loaded: the UI
 * is text-only, so the platform side only needs labels, packages and battery.
 */
class MainActivity : FlutterActivity() {
    private val channelName = "dev.ssrinivas/minimal"

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, channelName)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "getApps" -> result.success(getApps())
                    "launch" -> {
                        val pkg = call.argument<String>("package")
                        result.success(pkg != null && launchApp(pkg))
                    }
                    "batteryLevel" -> result.success(batteryLevel())
                    "openHomeSettings" -> result.success(openHomeSettings())
                    "setTerminalWallpaper" -> {
                                                // Flutter decodes Dart ints as Long, so read Number.
                        val bg = (call.argument<Any>("bg") as? Number)?.toInt() ?: Color.BLACK
                        val fg = (call.argument<Any>("fg") as? Number)?.toInt() ?: Color.GREEN
                        val muted = (call.argument<Any>("muted") as? Number)?.toInt() ?: Color.GRAY
                        val accent = (call.argument<Any>("accent") as? Number)?.toInt() ?: fg
                        result.success(setTerminalWallpaper(bg, fg, muted, accent))
                    }
                    else -> result.notImplemented()
                }
            }
    }

    /**
     * Every activity that can appear in a launcher, minus this one. The
     * <queries> entry for MAIN/LAUNCHER in the manifest makes this visible on
     * Android 11+ without QUERY_ALL_PACKAGES.
     */
    private fun getApps(): List<Map<String, Any>> {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        val self = packageName
        return infos.asSequence()
            .filter { it.activityInfo.packageName != self }
            .map {
                mapOf(
                    "package" to it.activityInfo.packageName,
                    "label" to it.loadLabel(pm).toString().trim(),
                )
            }
            .filter { (it["label"] as String).isNotEmpty() }
            .distinctBy { it["package"] }
            .sortedBy { (it["label"] as String).lowercase() }
            .toList()
    }

    private fun launchApp(pkg: String): Boolean {
        val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return try {
            startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun batteryLevel(): Int {
        val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
    }

    /**
     * Draws a terminal-styled wallpaper and applies it to the lock screen (and
     * home, which this launcher paints over anyway). One UI owns the keyguard's
     * clock and notifications, so a launcher can only reach the background.
     */
    private fun setTerminalWallpaper(bg: Int, fg: Int, muted: Int, accent: Int): Boolean {
        return try {
            val metrics = resources.displayMetrics
            val width = metrics.widthPixels
            val height = metrics.heightPixels
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(bg)

            // Faint CRT scanlines.
            val scan = Paint().apply {
                color = Color.argb(20, 0, 0, 0)
                strokeWidth = 1f
            }
            var y = 0f
            while (y < height) {
                canvas.drawLine(0f, y, width.toFloat(), y, scan)
                y += 3f
            }

            val prompt = Paint().apply {
                isAntiAlias = true
                color = accent
                typeface = Typeface.MONOSPACE
                textSize = height * 0.020f
            }
            val caption = Paint().apply {
                isAntiAlias = true
                color = muted
                typeface = Typeface.MONOSPACE
                textSize = height * 0.014f
            }
            val text = "srj@s24:~\$"
            val x = width * 0.08f
            val baseline = height * 0.80f
            canvas.drawText(text, x, baseline, prompt)
            val cursorLeft = x + prompt.measureText(text) + width * 0.012f
            canvas.drawRect(
                cursorLeft,
                baseline - height * 0.017f,
                cursorLeft + width * 0.012f,
                baseline,
                Paint().apply { color = accent },
            )
            canvas.drawText("TTY1  ·  srj terminal phone", x, height * 0.835f, caption)

            val wm = WallpaperManager.getInstance(this)
            wm.setBitmap(bitmap, null, false, WallpaperManager.FLAG_SYSTEM)
            wm.setBitmap(bitmap, null, false, WallpaperManager.FLAG_LOCK)
            Toast.makeText(this, "lock screen wallpaper set", Toast.LENGTH_SHORT).show()
            true
        } catch (e: Exception) {
            Log.e("TerminalWallpaper", "wallpaper failed", e)
            false
        }
    }

    private fun openHomeSettings(): Boolean {
        val intents = listOf(
            Intent(Settings.ACTION_HOME_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (intent in intents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startActivity(intent)
                return true
            } catch (e: Exception) {
                // try the next, more general action
            }
        }
        return false
    }
}
