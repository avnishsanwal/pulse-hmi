package com.pulsehmi.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/**
 * Over-the-air updates from the project's PUBLIC GitHub Releases — no token needed.
 *
 * check() asks the GitHub API for the latest release and returns it only when it is newer than the
 * build that is running. download() pulls the APK to the cache; install() hands it to Android's own
 * package installer (the user still confirms in the system dialog). Read-only networking; we never
 * send anything about the user. If the scooter blocks self-install, the download still works and the
 * only missing step is that final system "Install" tap.
 */
object OtaUpdater {
    private const val LATEST = "https://api.github.com/repos/avnishsanwal/pulse-hmi/releases/latest"
    private const val UA = "Pulse-HMI-Updater"   // GitHub requires a User-Agent; generic, never the user's info
    const val FILE = "pulse-update.apk"

    data class Release(val version: String, val notes: String, val url: String, val size: Long)

    /** The newest release found by the last check(), kept so install() knows what to fetch. */
    @Volatile var pending: Release? = null

    /** versionName of the build currently installed (e.g. "0.20"). */
    fun currentVersion(ctx: Context): String =
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0" } catch (_: Exception) { "0" }

    /** GET the latest release. Returns it only if it is newer than the running build, else null. */
    fun check(ctx: Context): Release? {
        return try {
            val c = (URL(LATEST).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", UA)
                connectTimeout = 10000; readTimeout = 15000
            }
            val ok = c.responseCode in 200..299
            val body = if (ok) c.inputStream.bufferedReader().use { it.readText() } else ""
            c.disconnect()
            if (!ok) return null
            val o = JSONObject(body)
            val tag = o.optString("tag_name").removePrefix("v").removePrefix("V").trim()
            val notes = o.optString("body", "")
            val assets = o.optJSONArray("assets") ?: return null
            var url = ""; var size = 0L
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk", true)) {
                    url = a.optString("browser_download_url"); size = a.optLong("size"); break
                }
            }
            if (tag.isEmpty() || url.isEmpty()) return null
            if (!isNewer(tag, currentVersion(ctx))) { pending = null; return null }
            Release(tag, notes, url, size).also { pending = it }
        } catch (_: Exception) { null }
    }

    /** true when `latest` (e.g. "0.21") is a higher version number than `current` ("0.20"). */
    fun isNewer(latest: String, current: String): Boolean {
        val a = latest.split(".").map { it.toIntOrNull() ?: 0 }
        val b = current.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Download the APK to the cache (overwrites any previous one). Returns the file, or null on failure. */
    fun download(ctx: Context, url: String): File? {
        return try {
            val c = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
                connectTimeout = 10000; readTimeout = 60000
            }
            val ok = c.responseCode in 200..299
            if (!ok) { c.disconnect(); return null }
            val f = File(ctx.cacheDir, FILE)
            c.inputStream.use { inp -> f.outputStream().use { out -> inp.copyTo(out, 64 * 1024) } }
            c.disconnect()
            if (f.length() > 0) f else null
        } catch (_: Exception) { null }
    }

    /** Hand the downloaded APK to the system installer via our own file provider. */
    fun install(ctx: Context, file: File) {
        val uri = Uri.parse("content://${ctx.packageName}.fileprovider/${file.name}")
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(i)
    }
}
