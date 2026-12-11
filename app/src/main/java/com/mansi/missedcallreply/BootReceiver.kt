package com.mansi.missedcallreply

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // फ़ोन चालू होने पर कुछ अलग से करने की ज़रूरत नहीं है,
        // CallReceiver मैनिफेस्ट से अपने-आप चालू रहता है।
    }
}
