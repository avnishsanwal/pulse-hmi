package com.pulsehmi.app

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.util.Log

/**
 * Server side of `com.android.hmiserverapp.IClientServiceInterfaceCallback` (Gen 3 / HHMIS 7.1.30).
 *
 * The stock HMI service calls this back with every telemetry update. We decode the update
 * transactions (void/bool/int/string/float + range-by-mode) and forward each one by its event
 * name; the rest are acknowledged and ignored. Runs on a binder pool thread.
 */
class HhmisCallback(
    private val onEvent: (String, Any?) -> Unit,
    private val onRange: (Int, Int, Int, Int) -> Unit,
) : Binder() {
    companion object {
        const val DESCRIPTOR = "com.android.hmiserverapp.IClientServiceInterfaceCallback"
        private const val TAG = "HhmisCallback"
        private const val TX_RANGE_BY_MODE = 13
        private const val TX_VOID_UPDATE = 16
        private const val TX_BOOL_UPDATE = 17
        private const val TX_INT_UPDATE = 18
        private const val TX_STRING_UPDATE = 19
        private const val TX_FLOAT_UPDATE = 20
    }

    init { attachInterface(null, DESCRIPTOR) }

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        if (code < IBinder.FIRST_CALL_TRANSACTION || code > IBinder.LAST_CALL_TRANSACTION) {
            return super.onTransact(code, data, reply, flags)
        }
        try {
            data.enforceInterface(DESCRIPTOR)
            when (code) {
                TX_VOID_UPDATE -> readCmd(data)?.let { onEvent(HhmisEvents.event(it), null) }
                TX_BOOL_UPDATE -> { val c = readCmd(data); val v = data.readInt() != 0; if (c != null) onEvent(HhmisEvents.event(c), v) }
                TX_INT_UPDATE -> { val c = readCmd(data); val v = data.readInt(); if (c != null) onEvent(HhmisEvents.event(c), v) }
                TX_STRING_UPDATE -> { val c = readCmd(data); val v = data.readString() ?: ""; if (c != null) onEvent(HhmisEvents.event(c), v) }
                TX_FLOAT_UPDATE -> { val c = readCmd(data); val v = data.readFloat(); if (c != null) onEvent(HhmisEvents.event(c), v) }
                TX_RANGE_BY_MODE -> { val a = data.readInt(); val b = data.readInt(); val cc = data.readInt(); onRange(a, b, cc, data.readInt()) }
                else -> { /* other callbacks (passcode, popups, hw info...) — acknowledge and ignore */ }
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "dropped callback $code: $e")
        }
        reply?.writeNoException()
        return true
    }

    /** A parcelled enum is a presence flag followed by its ordinal. */
    private fun readCmd(d: Parcel): Int? = if (d.readInt() != 0) d.readInt() else null
}
