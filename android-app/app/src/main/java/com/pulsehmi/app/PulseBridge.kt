package com.pulsehmi.app

import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.widget.TextView
import java.util.Locale

/**
 * Turns the HHMIS telemetry stream into the Pulse dashboard's data shape and pushes it into the
 * WebView via `window.OpenDashBridge.update({...})`. Also keeps a small on-screen status line so
 * the connection and raw values can be read from a photo (no laptop needed).
 *
 * [onEvent] arrives on a binder pool thread and only updates fields. The WebView is refreshed at a
 * fixed ~10 Hz on the main thread (throttled), so a flood of events can never saturate the UI —
 * that per-event refresh is what made v0.4 freeze.
 */
class PulseBridge(private val web: WebView, private val status: TextView) {
    companion object { private const val FLUSH_MS = 100L }   // ~10 Hz WebView refresh

    private val main = Handler(Looper.getMainLooper())

    @Volatile private var pageReady = false
    @Volatile private var conn = "starting\u2026"

    // latest values from the scooter
    @Volatile private var speed = 0
    @Volatile private var soc = 0
    @Volatile private var range = 0
    @Volatile private var volt = 0f
    @Volatile private var curr = 0f
    @Volatile private var odo = 0L
    @Volatile private var stateName = "PARK"
    @Volatile private var modeRaw = -1
    @Volatile private var driveMode = ""
    @Volatile private var modeKnown = false
    @Volatile private var left = false
    @Volatile private var right = false
    @Volatile private var cruise = false
    @Volatile private var highBeam = false
    @Volatile private var lowBeam = false
    @Volatile private var beamKnown = false
    @Volatile private var posLamp = false   // DRL / position lamp (BOOL_POSITION_LAMP_STATUS)
    @Volatile private var hazard = false
    @Volatile private var hazardKnown = false
    @Volatile private var sideStand = false
    @Volatile private var trunkStatus = -1
    @Volatile private var trunkKnown = false
    @Volatile private var avg = ""
    @Volatile private var dist = ""
    @Volatile private var evCount = 0L
    // charging / health / stats — fed to the Charging, Ride Modes and Lock screens
    @Volatile private var battTemp = Float.NaN
    @Volatile private var motorTemp = Float.NaN
    @Volatile private var ttfMin = -1
    @Volatile private var plugged = false
    @Volatile private var topSpeed = ""
    @Volatile private var effDay = ""
    @Volatile private var regenDay = ""
    @Volatile private var distEco = ""
    @Volatile private var distNormal = ""
    @Volatile private var distSport = ""
    @Volatile private var distHyper = ""
    @Volatile private var distDay = ""
    @Volatile private var userName = ""
    // warnings / alerts — surfaced as banners
    @Volatile private var notifMsg = ""
    @Volatile private var brakeWorn = false
    @Volatile private var thermal = 0
    @Volatile private var tyre = 0
    @Volatile private var fall = 0
    @Volatile private var tow = 0
    // real range-by-mode from the HHMIS range callback (km)
    @Volatile private var rngNormal = -1
    @Volatile private var rngHyper = -1
    @Volatile private var rngSport = -1
    @Volatile private var rngEco = -1
    @Volatile private var diag = ""
    @Volatile private var mem = ""
    @Volatile private var flushScheduled = false

    /** Called once the Pulse page has loaded, so update() has something to call. */
    fun pageReady() {
        pageReady = true
        scheduleFlush()
        fetchDiag()
    }

    /** Connection-state text from HhmisClient (may be any thread). */
    fun status(s: String) { conn = s; main.post { paint() } }

    /** Live memory readout from MainActivity (any thread). */
    fun setMem(s: String) { mem = s; main.post { paint() } }

    /** One telemetry event, already resolved to its stock name. Runs on a binder pool thread. */
    fun onEvent(name: String, value: Any?) {
        when (name) {
            "INT_VEHICLE_SPEED" -> speed = asInt(value)
            "INT_BATTERY_SOC" -> soc = asInt(value)
            "FLOAT_BATTERY_OVERALL_SOC" -> { val f = asFloat(value).toInt(); if (f > 0) soc = f }
            "INT_VEHICLE_RANGE" -> range = asInt(value)
            "FLOAT_VEHICLE_VOLTAGE" -> volt = asFloat(value)
            "FLOAT_VEHICLE_CURRENT" -> curr = asFloat(value)
            "INT_VEHICLE_ODO" -> odo = asInt(value).toLong()
            "INT_VEHICLE_STATE" -> stateName = HhmisEvents.state(asInt(value))
            "STR_VEHICLE_DRIVE_MODE" -> { driveMode = value?.toString() ?: ""; modeKnown = true }
            "INT_PROFILE_MODE_UPDATE" -> { modeRaw = asInt(value); modeKnown = true }
            "BOOL_LEFT_INDICATOR_STATUS" -> left = asBool(value)
            "BOOL_RIGHT_INDICATOR_STATUS" -> right = asBool(value)
            "BOOL_CRUISE_CONTROL_STATUS" -> cruise = asBool(value)
            "BOOL_HIGH_BEAM_STATUS" -> { highBeam = asBool(value); beamKnown = true }
            "BOOL_LOW_BEAM_STATUS" -> { lowBeam = asBool(value); beamKnown = true }
            "BOOL_POSITION_LAMP_STATUS" -> posLamp = asBool(value)
            "BOOL_HAZARD_LIGHT_TOGGLE_STAT" -> { hazard = asBool(value); hazardKnown = true }
            "BOOL_SIDE_STAND_ICON_STATUS" -> sideStand = asBool(value)
            "INT_VEHICLE_TRUNK_STATUS" -> { trunkStatus = asInt(value); if (trunkStatus == 2 || trunkStatus == 3) trunkKnown = true }
            "STR_VEHICLE_AVG_SPEED" -> avg = value?.toString() ?: ""
            "STR_VEHICLE_DISTANCE_COVERED" -> dist = value?.toString() ?: ""
            "FLOAT_BATTERY_EFF_TEMP" -> battTemp = asFloat(value)
            "FLOAT_MOTOR_TEMPERATURE" -> motorTemp = asFloat(value)
            "INT_BATTERY_TIME_TO_FULL_CHARGE_UPDATE" -> ttfMin = asInt(value)
            "BOOL_VEHICLE_CONNECTOR_LATCHED" -> plugged = asBool(value)
            "STR_VEHICLE_TOP_SPEED" -> topSpeed = value?.toString() ?: ""
            "STR_RIDE_EFFICIENCY_UPDATED_FOR_THE_DAY" -> effDay = value?.toString() ?: ""
            "STR_REGEN_GENERATED_DURING_THE_DAY" -> regenDay = value?.toString() ?: ""
            "STR_VEHICLE_DISTANCE_COVERED_IN_ECO_MODE_FOR_THE_DAY" -> distEco = value?.toString() ?: ""
            "STR_VEHICLE_DISTANCE_COVERED_IN_NORMAL_MODE_FOR_THE_DAY" -> distNormal = value?.toString() ?: ""
            "STR_VEHICLE_DISTANCE_COVERED_IN_SPORT_MODE_FOR_THE_DAY" -> distSport = value?.toString() ?: ""
            "STR_VEHICLE_DISTANCE_COVERED_IN_HYPER_MODE_FOR_THE_DAY" -> distHyper = value?.toString() ?: ""
            "STR_VEHICLE_TOTAL_DISTANCE_DAY_WITH_METER" -> distDay = value?.toString() ?: ""
            "STR_PROFILE_USER_NAME" -> userName = value?.toString() ?: ""
            "STR_APP_NOTIFICATION_MESSAGE" -> notifMsg = value?.toString() ?: ""
            "BOOL_BRAKE_WORN_OUT_STATUS" -> brakeWorn = asBool(value)
            "INT_THERMAL_RUNAWAY" -> thermal = asInt(value)
            "INT_TYRE_PRESSURE_STATUS" -> tyre = asInt(value)
            "INT_FALL_DETECTION_ALERT" -> fall = asInt(value)
            "INT_TOW_THEFT_DETECTION_ALERT" -> tow = asInt(value)
            else -> { /* not shown yet */ }
        }
        evCount++
        scheduleFlush()
    }

    /** Range-by-mode callback → the Ride Modes screen (real per-mode range in km). */
    fun onRange(normal: Int, hyper: Int, sport: Int, eco: Int) {
        rngNormal = normal; rngHyper = hyper; rngSport = sport; rngEco = eco
        scheduleFlush()
    }

    // Coalesce: at most one WebView refresh per FLUSH_MS, however many events arrive in between.
    private fun scheduleFlush() {
        if (!flushScheduled) {
            flushScheduled = true
            main.postDelayed({ flushScheduled = false; flush() }, FLUSH_MS)
        }
    }

    private fun gear(): String = when (stateName) {
        "MOTOR_ON" -> if (cruise) "CRUISE" else "DRIVE"
        "REVERSE" -> "REVERSE"
        else -> "PARK"
    }

    // Prefer the self-describing drive-mode string; fall back to the int (that mapping is a guess).
    private fun mode(): String {
        val s = driveMode.lowercase(Locale.US)
        return when {
            s.contains("eco") -> "eco"
            s.contains("hyper") -> "hyper"
            s.contains("sport") -> "sport"
            s.contains("normal") -> "normal"
            modeRaw == 0 -> "eco"
            modeRaw == 2 -> "sport"
            modeRaw == 3 -> "hyper"
            else -> "normal"
        }
    }

    private fun beam(): Int = if (highBeam) 2 else if (lowBeam) 1 else 0

    // Instantaneous pack power. Sign convention gets confirmed from the first live ride.
    private fun powerKw(): Double = (volt * curr) / 1000.0

    private fun flush() {
        paint()
        if (!pageReady) return
        val js = StringBuilder("window.OpenDashBridge&&window.OpenDashBridge.update({")
        js.append("speed:").append(speed)
        js.append(",soc:").append(soc)
        js.append(",rangeNow:").append(range)
        js.append(",powerKw:").append(String.format(Locale.US, "%.1f", powerKw()))
        js.append(",odometer:'").append(grouped(odo)).append("'")
        js.append(",gearState:'").append(gear()).append("'")
        js.append(",leftInd:").append(left)
        js.append(",rightInd:").append(right)
        if (modeKnown) js.append(",mode:'").append(mode()).append("'")
        if (beamKnown) js.append(",beam:").append(beam())
        js.append(",drl:").append(posLamp)
        if (hazardKnown) js.append(",hazard:").append(hazard)
        js.append(",sideStand:").append(sideStand)
        js.append(",locked:").append(stateName == "LOCK" || stateName == "PASSCODE" || stateName == "ALARM")
        if (trunkKnown) js.append(",trunkOpen:").append(trunkStatus == 2)
        if (avg.isNotEmpty()) js.append(",tripAvg:'").append(esc(avg)).append("'")
        if (dist.isNotEmpty()) js.append(",tripDist:'").append(esc(dist)).append("'")
        js.append(",volt:").append(String.format(Locale.US, "%.1f", volt))
        js.append(",curr:").append(String.format(Locale.US, "%.1f", curr))
        js.append(",odoNum:").append(odo)
        val chargeW = Math.abs(volt * curr)
        js.append(",plugged:").append(plugged)
        js.append(",charging:").append(plugged && (chargeW > 60f || ttfMin > 0))
        js.append(",chargeW:").append(Math.round(chargeW))
        if (ttfMin > 0) js.append(",ttfMin:").append(ttfMin)
        if (!battTemp.isNaN()) js.append(",battTemp:").append(String.format(Locale.US, "%.0f", battTemp))
        if (!motorTemp.isNaN()) js.append(",motorTemp:").append(String.format(Locale.US, "%.0f", motorTemp))
        if (topSpeed.isNotEmpty()) js.append(",topSpeed:'").append(esc(topSpeed)).append("'")
        if (effDay.isNotEmpty()) js.append(",effDay:'").append(esc(effDay)).append("'")
        if (regenDay.isNotEmpty()) js.append(",regenDay:'").append(esc(regenDay)).append("'")
        if (distEco.isNotEmpty()) js.append(",distEco:'").append(esc(distEco)).append("'")
        if (distNormal.isNotEmpty()) js.append(",distNormal:'").append(esc(distNormal)).append("'")
        if (distSport.isNotEmpty()) js.append(",distSport:'").append(esc(distSport)).append("'")
        if (distHyper.isNotEmpty()) js.append(",distHyper:'").append(esc(distHyper)).append("'")
        if (distDay.isNotEmpty()) js.append(",distDay:'").append(esc(distDay)).append("'")
        if (userName.isNotEmpty()) js.append(",userName:'").append(esc(userName)).append("'")
        if (notifMsg.isNotEmpty()) js.append(",notifMsg:'").append(esc(notifMsg)).append("'")
        js.append(",brakeWorn:").append(brakeWorn)
        js.append(",thermal:").append(thermal)
        js.append(",tyre:").append(tyre)
        js.append(",fall:").append(fall)
        js.append(",tow:").append(tow)
        if (rngNormal >= 0) js.append(",rngNormal:").append(rngNormal)
        if (rngHyper >= 0) js.append(",rngHyper:").append(rngHyper)
        if (rngSport >= 0) js.append(",rngSport:").append(rngSport)
        if (rngEco >= 0) js.append(",rngEco:").append(rngEco)
        js.append("})")
        try { web.evaluateJavascript(js.toString(), null) } catch (_: Exception) {}
    }

    // One-shot read of the page's viewport/DPR, appended to the status line to debug crispness.
    private fun fetchDiag() {
        main.postDelayed({
            try {
                web.evaluateJavascript("window.__pulseDiag||''") { r ->
                    diag = (r ?: "").trim('"')
                    paint()
                }
            } catch (_: Exception) {}
        }, 700)
    }

    private fun paint() {
        status.text = String.format(
            Locale.US,
            "HHMIS %s  spd=%d soc=%d rng=%d  V=%.1f A=%.1f(%.2fkW)  st=%s md=%d/%s beam=%d stand=%d trunk=%d  L=%d R=%d  ev=%d  %s  %s",
            conn, speed, soc, range, volt, curr, powerKw(), stateName, modeRaw, driveMode, beam(),
            if (sideStand) 1 else 0, trunkStatus, if (left) 1 else 0, if (right) 1 else 0, evCount, diag, mem,
        )
    }

    private fun asInt(v: Any?): Int = when (v) {
        is Int -> v; is Float -> v.toInt(); is Boolean -> if (v) 1 else 0
        is String -> v.toIntOrNull() ?: 0; else -> 0
    }
    private fun asFloat(v: Any?): Float = when (v) {
        is Float -> v; is Int -> v.toFloat(); is String -> v.toFloatOrNull() ?: 0f; else -> 0f
    }
    private fun asBool(v: Any?): Boolean = when (v) {
        is Boolean -> v; is Int -> v != 0; is Float -> v != 0f; else -> false
    }
    private fun grouped(n: Long): String = String.format(Locale.US, "%,d", n).replace(",", " ")
    private fun esc(s: String): String = s.replace("\\", "\\\\").replace("'", "\\'")
}
