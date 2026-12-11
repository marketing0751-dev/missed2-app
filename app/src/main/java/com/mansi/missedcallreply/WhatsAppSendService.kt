package com.mansi.missedcallreply

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun saveDebug(context: Context, text: String) {
    val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putString(KEY_DEBUG, "[$time] $text").apply()
}

class WhatsAppSendService : AccessibilityService() {

    companion object {
        @Volatile
        private var instance: WhatsAppSendService? = null

        @Volatile
        private var pendingSince = 0L

        @Suppress("DEPRECATION")
        private fun isInstalled(context: Context, pkg: String): Boolean {
            return try {
                context.packageManager.getPackageInfo(pkg, 0)
                true
            } catch (e: PackageManager.NameNotFoundException) {
                false
            }
        }

        fun sendTo(context: Context, rawNumber: String) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val msg = prefs.getString(KEY_MESSAGE, DEFAULT_MESSAGE) ?: DEFAULT_MESSAGE
            val useBusiness = prefs.getBoolean(KEY_BUSINESS, true)

            var digits = rawNumber.filter { it.isDigit() }
            if (digits.length == 10) {
                digits = "91$digits"
            } else if (digits.length == 11 && digits.startsWith("0")) {
                digits = "91" + digits.substring(1)
            }
            if (digits.isEmpty()) return

            val uri = Uri.parse("https://wa.me/$digits?text=" + Uri.encode(msg))
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val pkg = if (useBusiness) "com.whatsapp.w4b" else "com.whatsapp"
            if (isInstalled(context, pkg)) intent.setPackage(pkg)

            pendingSince = System.currentTimeMillis()
            saveDebug(context, "WhatsApp खोला जा रहा है ($pkg), भेजने का बटन ढूँढ रहे हैं...")
            try {
                context.startActivity(intent)
            } catch (e: Exception) {
                pendingSince = 0L
                saveDebug(context, "WhatsApp खुल नहीं पाया: ${e.javaClass.simpleName}. 'दूसरे ऐप्स के ऊपर दिखाने की परमिशन' जाँचें")
                return
            }

            val svc = instance
            if (svc == null) {
                saveDebug(context, "ऐक्सेसिबिलिटी सर्विस चालू नहीं है, इसलिए भेजना नहीं हो पाएगा")
            } else {
                svc.startPolling()
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var lastTry = 0L

    private val pollTask = object : Runnable {
        override fun run() {
            if (pendingSince == 0L) return
            if (System.currentTimeMillis() - pendingSince > 25000) {
                giveUp()
                return
            }
            tryClickSend()
            if (pendingSince != 0L) handler.postDelayed(this, 600)
        }
    }

    private fun startPolling() {
        handler.removeCallbacks(pollTask)
        handler.postDelayed(pollTask, 1500)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (pendingSince == 0L) return
        if (System.currentTimeMillis() - lastTry < 300) return
        tryClickSend()
    }

    private fun tryClickSend() {
        if (pendingSince == 0L) return
        lastTry = System.currentTimeMillis()

        val roots = mutableListOf<AccessibilityNodeInfo>()
        rootInActiveWindow?.let { roots.add(it) }
        try {
            for (w in windows) {
                w.root?.let { roots.add(it) }
            }
        } catch (e: Exception) {
            // कुछ फ़ोन पर windows नहीं मिलती, कोई बात नहीं
        }

        for (root in roots) {
            val pkg = root.packageName?.toString() ?: continue
            if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") continue
            val node = findSendButton(root, 0) ?: continue
            if (clickNode(node)) {
                pendingSince = 0L
                handler.removeCallbacks(pollTask)
                saveDebug(this, "भेजने का बटन दबा दिया गया ($pkg)")
                handler.postDelayed({
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }, 1500)
                return
            }
        }
    }

    private fun isSendNode(n: AccessibilityNodeInfo): Boolean {
        val id = n.viewIdResourceName ?: ""
        val desc = (n.contentDescription?.toString() ?: "").lowercase()
        val text = (n.text?.toString() ?: "").lowercase()
        if (desc.contains("voice") || desc.contains("record")) return false
        if (id.endsWith(":id/send")) return true
        val words = listOf("send", "भेजें", "भेजे")
        return words.any { desc == it || desc.startsWith(it) || text == it }
    }

    private fun findSendButton(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > 25) return null
        if (isSendNode(node)) return node
        for (i in 0 until node.childCount) {
            val r = findSendButton(node.getChild(i), depth + 1)
            if (r != null) return r
        }
        return null
    }

    private fun clickNode(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var steps = 0
        while (cur != null && steps < 5) {
            if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            cur = cur.parent
            steps++
        }
        val r = Rect()
        node.getBoundsInScreen(r)
        if (r.width() > 0 && r.height() > 0) {
            val path = Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 80))
                .build()
            return dispatchGesture(gesture, null, null)
        }
        return false
    }

    private fun giveUp() {
        pendingSince = 0L
        val lines = mutableListOf<String>()
        val active = rootInActiveWindow
        lines.add("भेजने का बटन नहीं मिला। स्क्रीन पर ऐप: ${active?.packageName ?: "कोई नहीं"}")
        if (active != null) collectClickable(active, lines, 0)
        saveDebug(this, lines.take(25).joinToString("\n"))
    }

    private fun collectClickable(node: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (node == null || depth > 25 || out.size > 25) return
        if (node.isClickable) {
            val label = node.contentDescription ?: node.text ?: ""
            out.add("• ${node.viewIdResourceName ?: "-"} | $label")
        }
        for (i in 0 until node.childCount) {
            collectClickable(node.getChild(i), out, depth + 1)
        }
    }

    override fun onInterrupt() {}
}
