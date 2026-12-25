package com.pulsehmi.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log
import java.util.concurrent.Executor

/**
 * Binds the Ola stock HMI service (`com.android.hmiserverapp` / `VehicleParserService`),
 * registers our [HhmisCallback], and keeps the connection alive with a backoff retry.
 *
 * ALL binding work (bindService, addCallback, retries) runs on a dedicated background thread —
 * never the UI thread. `addCallback` is a blocking cross-process call, so running it on the main
 * thread is what froze v0.4. Telemetry callbacks already arrive on binder pool threads.
 * Read-only for telemetry. The only write is an explicit Open Trunk tap, which sends
 * VOID_UNLOCK_SEAT (unlock the boot) via [openTrunk] — never powertrain/BMS/throttle commands.
 */
class HhmisClient(
    private val context: Context,
    onEvent: (String, Any?) -> Unit,
    onRange: (Int, Int, Int, Int) -> Unit,
    private val onStatus: (String) -> Unit,
) {
    companion object {
        private const val TAG = "HhmisClient"
        private val COMPONENT = ComponentName(
            "com.android.hmiserverapp",
            "com.android.hmiserverapp.VehicleParserService",
        )
        private val BACKOFF = longArrayOf(1, 2, 4, 8, 16, 30)
        const val CMD_UNLOCK_SEAT = 26   // VOID_UNLOCK_SEAT ordinal in the Gen3 command contract
        const val CMD_RESET_TRIP_A = 29  // VOID_RESET_TRIPO_METER_A ordinal (reset Trip A)
    }

    private val thread = HandlerThread("hhmis-bind").apply { start() }
    private val bg = Handler(thread.looper)
    // Service-connection callbacks are delivered on this executor → off the UI thread.
    private val exec = Executor { r -> bg.post(r) }
    private val callback = HhmisCallback(onEvent, onRange)
    private var proxy: HhmisProxy? = null
    private var binder: IBinder? = null
    private var bound = false
    private var started = false
    private var attempt = 0
    private val rebind = Runnable { bind() }
    private val death = IBinder.DeathRecipient { bg.post { lost("binder died") } }

    private val connection = object : ServiceConnection {
        // Runs on the background thread (via exec), so the blocking addCallback never hits the UI.
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            val p = HhmisProxy(service)
            try {
                service.linkToDeath(death, 0)
            } catch (e: Exception) {
                Log.w(TAG, "linkToDeath: $e"); lost("linkToDeath failed"); return
            }
            binder = service
            proxy = p
            try {
                p.addCallback(callback)
            } catch (e: Exception) {
                Log.w(TAG, "addCallback: $e"); lost("addCallback failed"); return
            }
            attempt = 0
            onStatus("connected \u2713")
        }

        override fun onServiceDisconnected(name: ComponentName) = lost("disconnected")
        override fun onBindingDied(name: ComponentName) = lost("binding died")
        override fun onNullBinding(name: ComponentName) = lost("null binding (service refused)")
    }

    fun start() {
        bg.post { started = true; attempt = 0; bind() }
    }

    /**
     * Send the one write command this app ever issues: unlock the seat (open the boot).
     * Called only from an explicit Open Trunk tap; the UI blocks it while moving. Runs off the UI thread.
     */
    fun openTrunk() {
        bg.post {
            val p = proxy
            if (p == null || !p.isAlive) { Log.w(TAG, "openTrunk: not connected"); return@post }
            try { p.voidCmd(CMD_UNLOCK_SEAT) } catch (e: Exception) { Log.w(TAG, "openTrunk: $e") }
        }
    }

    /** Reset Trip A (VOID_RESET_TRIPO_METER_A). The UI only calls this when stopped (< 2 km/h). */
    fun resetTripA() {
        bg.post {
            val p = proxy
            if (p == null || !p.isAlive) { Log.w(TAG, "resetTripA: not connected"); return@post }
            try { p.voidCmd(CMD_RESET_TRIP_A) } catch (e: Exception) { Log.w(TAG, "resetTripA: $e") }
        }
    }

    fun stop() {
        bg.post {
            started = false
            bg.removeCallbacks(rebind)
            dropBinder()
            unbind()
        }
        thread.quitSafely()
    }

    private fun bind() {
        if (!started) return
        onStatus("connecting\u2026 (try ${attempt + 1})")
        val ok = try {
            context.bindService(Intent().setComponent(COMPONENT), Context.BIND_AUTO_CREATE, exec, connection)
        } catch (e: SecurityException) {
            onStatus("bind refused: ${e.message}"); false
        }
        bound = ok
        if (!ok) {
            try { context.unbindService(connection) } catch (_: Exception) {}
            scheduleRebind("service not found / refused")
        }
    }

    private fun lost(reason: String) {
        onStatus("reconnecting ($reason)")
        dropBinder()
        unbind()
        if (started) scheduleRebind(reason)
    }

    private fun dropBinder() {
        try { binder?.unlinkToDeath(death, 0) } catch (_: Exception) {}
        binder = null
        proxy = null
    }

    private fun unbind() {
        if (bound) {
            try { context.unbindService(connection) } catch (_: Exception) {}
            bound = false
        }
    }

    private fun scheduleRebind(reason: String) {
        bg.removeCallbacks(rebind)
        val secs = BACKOFF[minOf(attempt, BACKOFF.size - 1)]
        attempt++
        bg.postDelayed(rebind, secs * 1000)
    }
}
