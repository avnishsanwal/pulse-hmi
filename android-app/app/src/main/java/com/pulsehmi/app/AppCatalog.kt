package com.pulsehmi.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Base64
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/**
 * The scooter's own installed apps, for the Pulse Apps page and the Android-Auto / CarPlay buttons.
 *
 * [refresh] enumerates every launchable app (the same set a normal launcher shows), with its label,
 * package and a small PNG icon, and caches it as JSON for the WebView to pull via `PulseNative.listApps()`.
 * [launch] opens one by package; [launchTarget] resolves the "aa" / "carplay" buttons to the installed
 * OpenAuto / OpenPlay app (by known package, else by matching the app's visible name).
 *
 * Read-only apart from starting an activity the user tapped. [refresh] is heavy (icon encoding) — call
 * it off the UI thread.
 */
class AppCatalog(private val context: Context) {

    @Volatile
    var json: String = "[]"
        private set

    private data class App(val label: String, val pkg: String, val icon: String)

    /** Build the launchable-app list with icons. Heavy — call on a background thread. */
    fun refresh() {
        try {
            val pm = context.packageManager
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            @Suppress("DEPRECATION", "QueryPermissionsNeeded")
            val resolved = pm.queryIntentActivities(main, 0)
            val seen = HashSet<String>()
            val apps = ArrayList<App>()
            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == context.packageName) continue
                if (!seen.add(pkg)) continue
                val label = try { ri.loadLabel(pm)?.toString() } catch (e: Exception) { null } ?: pkg
                if (isHidden(label, pkg)) continue
                val icon = try { iconDataUri(ri.loadIcon(pm)) } catch (e: Exception) { "" }
                apps.add(App(label, pkg, icon))
            }
            apps.sortBy { it.label.lowercase() }
            val arr = JSONArray()
            for (a in apps) {
                arr.put(JSONObject().put("label", a.label).put("pkg", a.pkg).put("icon", a.icon))
            }
            json = arr.toString()
        } catch (e: Exception) {
            Log.w(TAG, "refresh: $e")
        }
    }

    /** Open an installed app by package name. Returns false if it has no launch activity. */
    fun launch(pkg: String): Boolean {
        return try {
            val i = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
            true
        } catch (e: Exception) {
            Log.w(TAG, "launch($pkg): $e"); false
        }
    }

    /** Resolve the Home dock's "aa" / "carplay" button to the installed app and open it. */
    fun launchTarget(which: String): Boolean {
        val w = which.lowercase()
        val packages: List<String>
        val keywords: List<String>
        if (w.contains("car") || w.contains("play")) {
            packages = CARPLAY_PACKAGES; keywords = CARPLAY_WORDS
        } else {
            packages = AA_PACKAGES; keywords = AA_WORDS
        }
        for (p in packages) if (launch(p)) return true
        // Fall back to matching the app's visible name / package against the keyword list.
        return try {
            val pm = context.packageManager
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            @Suppress("DEPRECATION", "QueryPermissionsNeeded")
            val resolved = pm.queryIntentActivities(main, 0)
            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                val label = (try { ri.loadLabel(pm)?.toString() } catch (e: Exception) { null } ?: "").lowercase()
                val pl = pkg.lowercase()
                if (keywords.any { label.contains(it) || pl.contains(it.replace(" ", "")) }) {
                    if (launch(pkg)) return true
                }
            }
            false
        } catch (e: Exception) {
            Log.w(TAG, "launchTarget($which): $e"); false
        }
    }

    private fun iconDataUri(d: Drawable): String {
        val size = 96
        val bmp: Bitmap = if (d is BitmapDrawable && d.bitmap != null) {
            Bitmap.createScaledBitmap(d.bitmap, size, size, true)
        } else {
            val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            d.setBounds(0, 0, size, size)
            d.draw(c)
            b
        }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        return "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    /** Hide system / developer / non-user apps from the Pulse Apps grid. */
    private fun isHidden(label: String, pkg: String): Boolean {
        if (label == pkg) return true                       // no real label (raw package/component)
        val l = label.lowercase(); val p = pkg.lowercase()
        if (l.contains(".mainactivity") || l.endsWith(".activity")) return true
        for (w in HIDE_WORDS) if (l.contains(w) || p.contains(w)) return true
        return false
    }

    companion object {
        private const val TAG = "AppCatalog"
        // Substrings (label or package) that mark an app as system/dev junk — kept off the Apps page.
        private val HIDE_WORDS = listOf(
            "mtk", "lbe", "nonframework", "non-framework", "connectivity",
            "evnavigation", "sample", "webview", "web view",
        )
        // Best-known packages, tried first; the name-match fallback covers anything else.
        private val AA_PACKAGES = listOf(
            "com.bluewavestudio.openautopro",
            "projekt.auto.hu",
            "ca.yyx.hu",
            "com.google.android.projection.gearhead",
        )
        private val CARPLAY_PACKAGES = listOf(
            "com.openplay.app",
            "com.carlinkit.carplay",
            "com.zjinnova.carplay",
        )
        private val AA_WORDS = listOf("openauto", "open auto", "android auto", "headunit", "gearhead", "aa gateway")
        private val CARPLAY_WORDS = listOf("openplay", "open play", "carplay", "car play", "carlink")
    }
}
