package com.pulsehmi.app

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.Settings
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import org.json.JSONObject

/**
 * Pulse HMI — Milestone B (live data).
 *
 * A full-screen WebView that shows the user's Pulse design from assets/pulse/index.html, fed by
 * real scooter telemetry: [HhmisClient] binds the stock HMI service and [PulseBridge] maps each
 * event into `window.OpenDashBridge.update({...})`. A small status line (tap to hide) reports the
 * connection, raw values, and a live RAM readout so we can judge memory use from a photo.
 */
class MainActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var bridge: PulseBridge
    private var client: HhmisClient? = null
    private lateinit var catalog: AppCatalog
    private lateinit var statusLine: TextView
    private var sensorManager: SensorManager? = null
    private var lightSensor: Sensor? = null
    private var autoBright = true
    private var audio: AudioManager? = null

    private val memHandler = Handler(Looper.getMainLooper())
    private val memTick = object : Runnable {
        override fun run() {
            bridge.setMem(memLine())
            memHandler.postDelayed(this, 3000)   // sample every 3s
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        web = WebView(this)
        web.setBackgroundColor(0xFF000000.toInt())
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true          // honor the page viewport (width=device-width) so the 1280x768 panel renders 1:1
            loadWithOverviewMode = true
        }

        catalog = AppCatalog(applicationContext)
        audio = getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        // JS→native hooks the Pulse page uses: open the boot, launch an app, and list installed apps.
        web.addJavascriptInterface(object {
            @JavascriptInterface
            fun openTrunk() { client?.openTrunk() }

            /** JSON array of the scooter's launchable apps (label, pkg, icon) for the Apps page. */
            @JavascriptInterface
            fun listApps(): String = catalog.json

            /** Open an installed app by package name (from an Apps-page tile). */
            @JavascriptInterface
            fun launchPackage(pkg: String): Boolean = catalog.launch(pkg)

            /** Open the Android-Auto ("aa") or CarPlay ("carplay") projection app. */
            @JavascriptInterface
            fun launchApp(which: String): Boolean = catalog.launchTarget(which)

            /** Screen brightness 0–100 for this window (manual; turns adaptive off). */
            @JavascriptInterface
            fun setBrightness(pct: Int) { autoBright = false; runOnUiThread { applyBrightness(pct / 100f) } }

            /** Enable/disable light-sensor adaptive brightness. */
            @JavascriptInterface
            fun setAutoBright(on: Boolean) {
                autoBright = on
                if (on) try {
                    if (Settings.System.canWrite(this@MainActivity))
                        Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
                } catch (_: Exception) {}
            }

            /** Media volume 0–100 (STREAM_MUSIC). */
            @JavascriptInterface
            fun setVolume(pct: Int) { runOnUiThread { applyVolume(pct) } }

            /** Whether the app may drive the real panel backlight (system brightness). */
            @JavascriptInterface
            fun canWriteSettings(): Boolean = try { Settings.System.canWrite(this@MainActivity) } catch (_: Exception) { false }

            /** One-time "Modify system settings" grant so the brightness bar can dim the real panel. */
            @JavascriptInterface
            fun requestWriteSettings() {
                try {
                    if (!Settings.System.canWrite(this@MainActivity)) {
                        val i = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(i)
                    }
                } catch (_: Exception) {}
            }

            /** Open the scooter's real Android Wi-Fi panel (where the user actually connects). */
            @JavascriptInterface
            fun openWifiPanel() {
                try { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
            }

            /** Open the scooter's real Android Bluetooth panel. */
            @JavascriptInterface
            fun openBtPanel() {
                try { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
            }

            /** Live connectivity snapshot for Settings → Connection: {wifiOn, ip, bt}. */
            @JavascriptInterface
            fun connInfo(): String {
                var wifiOn = false; var ip = ""; var bt = false
                try {
                    val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                    wifiOn = wm?.isWifiEnabled == true
                    val a = wm?.connectionInfo?.ipAddress ?: 0
                    if (a != 0) ip = "${a and 0xff}.${a shr 8 and 0xff}.${a shr 16 and 0xff}.${a shr 24 and 0xff}"
                } catch (_: Exception) {}
                try { bt = android.bluetooth.BluetoothAdapter.getDefaultAdapter()?.isEnabled == true } catch (_: Exception) {}
                return "{\"wifiOn\":$wifiOn,\"ip\":\"$ip\",\"bt\":$bt}"
            }

            /** Open the scooter's full Android Settings. */
            @JavascriptInterface
            fun openSystemSettings() { try { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }

            /** Open Android date & time settings. */
            @JavascriptInterface
            fun openDateSettings() { try { startActivity(Intent(Settings.ACTION_DATE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }

            /** Open this app's own Android app-info page. */
            @JavascriptInterface
            fun openAppSettings() { try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }

            /** Reset Trip A on the scooter (the page gates this to < 2 km/h). */
            @JavascriptInterface
            fun resetTripA() { client?.resetTripA() }

            /** Reveal/hide the calibration debug line (hidden by default). */
            @JavascriptInterface
            fun toggleDebug() { runOnUiThread { statusLine.visibility = if (statusLine.visibility == View.VISIBLE) View.GONE else View.VISIBLE } }

            /** Real device identity for Settings → System & Vehicle. */
            @JavascriptInterface
            fun deviceInfo(): String =
                "{\"model\":\"${Build.MODEL}\",\"android\":\"${Build.VERSION.RELEASE}\",\"sdk\":${Build.VERSION.SDK_INT},\"build\":\"${Build.DISPLAY}\",\"maker\":\"${Build.MANUFACTURER}\"}"

            /** Installed version name, for the Settings → Updates row. */
            @JavascriptInterface
            fun appVersion(): String = OtaUpdater.currentVersion(applicationContext)

            /** Whether this app may install packages (the user granted "Allow from this source"). */
            @JavascriptInterface
            fun canInstall(): Boolean = canInstallPkgs()

            /** Send the user to the one-time "Allow from this source" install-permission screen. */
            @JavascriptInterface
            fun allowInstall() { runOnUiThread { openInstallPerm() } }

            /** Check GitHub Releases for a newer build; the result arrives via window.__ota(info|null). */
            @JavascriptInterface
            fun checkUpdate() { Thread { val r = OtaUpdater.check(applicationContext); runOnUiThread { notifyOta(r, true) } }.start() }

            /** Download the pending update and hand it to the system installer (asks for the grant first if needed). */
            @JavascriptInterface
            fun installUpdate() {
                if (!canInstallPkgs()) { runOnUiThread { openInstallPerm(); otaProgress("need-permission") }; return }
                val r = OtaUpdater.pending ?: return
                runOnUiThread { otaProgress("downloading") }
                Thread {
                    val f = OtaUpdater.download(applicationContext, r.url)
                    runOnUiThread {
                        if (f != null) { otaProgress("installing"); OtaUpdater.install(applicationContext, f) }
                        else otaProgress("failed")
                    }
                }.start()
            }
        }, "PulseNative")

        statusLine = TextView(this).apply {
            setTextColor(Color.WHITE)
            setBackgroundColor(0x99000000.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(18, 6, 18, 6)
            text = "HHMIS: starting\u2026"
            visibility = View.GONE   // hidden by default; 5-tap the top-left corner to reveal for calibration
            setOnClickListener { visibility = View.GONE }
        }

        bridge = PulseBridge(web, statusLine)
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                bridge.pageReady()
                view.postDelayed({ autoCheckOta() }, 3500)   // silent OTA check once the dash is up
            }
        }

        val root = FrameLayout(this)
        root.addView(web, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        root.addView(statusLine, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.TOP })
        setContentView(root)

        web.loadUrl("file:///android_asset/pulse/index.html")

        // Start reading the scooter. Read-only for telemetry; the only write is an Open Trunk tap.
        client = HhmisClient(applicationContext, bridge::onEvent, bridge::onRange, bridge::status)
        client?.start()

        // Build the installed-apps catalogue once, off the UI thread (icon encoding is heavy).
        Thread { catalog.refresh() }.start()

        memHandler.post(memTick)
        registerLight()
        enterImmersive()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersive()
    }

    @Suppress("DEPRECATION")
    private fun enterImmersive() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
    }

    // Read-only snapshot of memory: our app's PSS (summed across our processes), plus the device's
    // free/total RAM and whether the system is under memory pressure. No permissions needed.
    private fun memLine(): String {
        return try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val pids = (am.runningAppProcesses ?: emptyList())
                .filter { it.processName.startsWith(packageName) }
                .map { it.pid }
                .toMutableList()
            val myPid = android.os.Process.myPid()
            if (!pids.contains(myPid)) pids.add(myPid)
            val pssMb = am.getProcessMemoryInfo(pids.toIntArray()).sumOf { it.totalPss } / 1024
            val mb = 1048576L
            "RAM app~${pssMb}MB free ${mi.availMem / mb}/${mi.totalMem / mb}MB low=${if (mi.lowMemory) 1 else 0}"
        } catch (e: Exception) {
            "RAM n/a"
        }
    }

    // Ambient-light driven brightness + an Auto (dark/light) signal for the page.
    private val lightListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val lux = e.values.getOrNull(0) ?: return
            if (autoBright) {
                val b = (0.12f + (Math.min(lux, 2000f) / 2000f) * 0.88f).coerceIn(0.08f, 1f)
                applyBrightness(b)
            }
            try { web.evaluateJavascript("window.__lux&&window.__lux(${lux.toInt()})", null) } catch (_: Exception) {}
        }
        override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    }

    private fun registerLight() {
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
        lightSensor?.let { sensorManager?.registerListener(lightListener, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    private fun applyBrightness(v: Float) {
        val b = v.coerceIn(0.02f, 1f)
        val lp = window.attributes
        lp.screenBrightness = b
        window.attributes = lp
        // Drive the real panel backlight too, if the user granted "Modify system settings".
        try {
            if (Settings.System.canWrite(this)) {
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, Math.round(b * 255))
            }
        } catch (_: Exception) {}
    }

    private fun applyVolume(pct: Int) {
        val am = audio ?: return
        try {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val vol = Math.round(pct.coerceIn(0, 100) / 100f * max)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, vol, 0)
        } catch (_: Exception) {}
    }

    // ---- OTA (over-the-air updates from the public GitHub Releases) ----
    private fun canInstallPkgs(): Boolean =
        try { packageManager.canRequestPackageInstalls() } catch (_: Exception) { false }

    private fun openInstallPerm() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }

    /** Tell the page about a check result: window.__ota(info), or {none:true} on a manual "up to date". */
    private fun notifyOta(r: OtaUpdater.Release?, manual: Boolean) {
        val arg = if (r == null) (if (manual) "{\"none\":true}" else "null")
            else "{\"version\":${JSONObject.quote(r.version)},\"notes\":${JSONObject.quote(r.notes)},\"size\":${r.size}}"
        try { web.evaluateJavascript("window.__ota&&window.__ota($arg)", null) } catch (_: Exception) {}
    }

    private fun otaProgress(state: String) {
        try { web.evaluateJavascript("window.__otaProgress&&window.__otaProgress(${JSONObject.quote(state)})", null) } catch (_: Exception) {}
    }

    /** Silent check a few seconds after the page loads; the page shows a card only if a newer build exists. */
    private fun autoCheckOta() {
        Thread { val r = OtaUpdater.check(applicationContext); runOnUiThread { notifyOta(r, false) } }.start()
    }

    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        memHandler.removeCallbacks(memTick)
        sensorManager?.unregisterListener(lightListener)
        client?.stop()
        super.onDestroy()
    }
}
