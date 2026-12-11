package com.mansi.missedcallreply

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager

class CallReceiver : BroadcastReceiver() {

    companion object {
        private var wasRinging = false
        private var wasAnswered = false
        private var lastNumber: String? = null
    }

    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                wasRinging = true
                wasAnswered = false
                if (!number.isNullOrBlank()) lastNumber = number
            }
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                wasAnswered = true
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                if (wasRinging && !wasAnswered) {
                    val target = lastNumber ?: latestMissedNumber(context)
                    if (!target.isNullOrBlank()) {
                        WhatsAppSendService.sendTo(context, target)
                    }
                }
                wasRinging = false
                wasAnswered = false
                lastNumber = null
            }
        }
    }

    private fun latestMissedNumber(context: Context): String? {
        return try {
            val cursor = context.contentResolver.query(
                android.provider.CallLog.Calls.CONTENT_URI,
                arrayOf(android.provider.CallLog.Calls.NUMBER),
                "${android.provider.CallLog.Calls.TYPE} = ?",
                arrayOf(android.provider.CallLog.Calls.MISSED_TYPE.toString()),
                "${android.provider.CallLog.Calls.DATE} DESC"
            )
            cursor?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (e: SecurityException) {
            null
        }
    }
}
