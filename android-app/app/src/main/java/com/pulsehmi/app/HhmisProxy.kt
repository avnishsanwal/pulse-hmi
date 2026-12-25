package com.pulsehmi.app

import android.os.IBinder
import android.os.Parcel

/**
 * Client side of `com.android.hmiserverapp.IClientServiceInterface` (Ola Gen 3 / HHMIS 7.1.30).
 *
 * Hand-rolled from the stock service's transaction codes (same technique OpenDash uses) because
 * the real AIDL carries parcelable enums we'd otherwise have to reproduce byte-for-byte.
 * We only use [addCallback] for reading; the *Cmd helpers are here for later (sending commands).
 */
class HhmisProxy(private val remote: IBinder) {
    companion object {
        const val DESCRIPTOR = "com.android.hmiserverapp.IClientServiceInterface"
        private const val TX_ADD_CALLBACK = 1
        private const val TX_VOID_CMD = 14
        private const val TX_BOOL_CMD = 15
        private const val TX_INT_CMD = 16
        private const val TX_STRING_CMD = 17
    }

    val isAlive: Boolean get() = remote.isBinderAlive

    fun addCallback(cb: IBinder) = transact(TX_ADD_CALLBACK, oneway = false) { writeStrongBinder(cb) }

    fun voidCmd(cmd: Int) = transact(TX_VOID_CMD, oneway = true) { writeCmd(cmd) }
    fun intCmd(cmd: Int, value: Int) = transact(TX_INT_CMD, oneway = true) { writeCmd(cmd); writeInt(value) }
    fun boolCmd(cmd: Int, value: Boolean) = transact(TX_BOOL_CMD, oneway = true) { writeCmd(cmd); writeInt(if (value) 1 else 0) }
    fun stringCmd(cmd: Int, value: String) = transact(TX_STRING_CMD, oneway = true) { writeCmd(cmd); writeString(value) }

    private fun Parcel.writeCmd(ordinal: Int) { writeInt(1); writeInt(ordinal) }

    private inline fun transact(code: Int, oneway: Boolean, write: Parcel.() -> Unit) {
        val data = Parcel.obtain()
        val reply = if (oneway) null else Parcel.obtain()
        try {
            data.writeInterfaceToken(DESCRIPTOR)
            data.write()
            remote.transact(code, data, reply, if (oneway) IBinder.FLAG_ONEWAY else 0)
            reply?.readException()
        } finally {
            reply?.recycle()
            data.recycle()
        }
    }
}
