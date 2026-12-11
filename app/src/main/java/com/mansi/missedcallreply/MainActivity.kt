package com.mansi.missedcallreply

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

const val PREFS = "missedcall_prefs"
const val KEY_MESSAGE = "message"
const val KEY_BUSINESS = "use_business"
const val KEY_DEBUG = "debug"
const val DEFAULT_MESSAGE =
    "नमस्ते! मैं अभी थोड़ा बिज़ी हूँ, थोड़ी देर में आपको कॉल करता हूँ। " +
    "अपॉइंटमेंट बुक करना हो तो इस लिंक पर क्लिक करें: https://example.com/book"

class MainActivity : AppCompatActivity() {

    private lateinit var debugView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 40)
        }

        val title = TextView(this).apply {
            text = "मिस्ड कॉल ऑटो रिप्लाई"
            textSize = 22f
        }

        val input = EditText(this).apply {
            setText(prefs.getString(KEY_MESSAGE, DEFAULT_MESSAGE))
            minLines = 4
        }

        val saveBtn = Button(this).apply {
            text = "मैसेज सेव करें"
            setOnClickListener {
                prefs.edit().putString(KEY_MESSAGE, input.text.toString()).apply()
                Toast.makeText(this@MainActivity, "सेव हो गया", Toast.LENGTH_SHORT).show()
            }
        }

        val waBtn = Button(this)
        fun refreshWa() {
            waBtn.text = if (prefs.getBoolean(KEY_BUSINESS, true))
                "WhatsApp: Business (बदलने के लिए दबाएँ)"
            else
                "WhatsApp: सामान्य (बदलने के लिए दबाएँ)"
        }
        refreshWa()
        waBtn.setOnClickListener {
            prefs.edit().putBoolean(KEY_BUSINESS, !prefs.getBoolean(KEY_BUSINESS, true)).apply()
            refreshWa()
        }

        val permBtn = Button(this).apply {
            text = "1. कॉल की परमिशन दें"
            setOnClickListener { askPermissions() }
        }

        val accBtn = Button(this).apply {
            text = "2. ऐक्सेसिबिलिटी चालू करें"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        val batBtn = Button(this).apply {
            text = "3. बैटरी रोक हटाएँ"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }

        val overlayBtn = Button(this).apply {
            text = "4. दूसरे ऐप्स के ऊपर दिखाने की परमिशन"
            setOnClickListener {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }

        val testInput = EditText(this).apply {
            hint = "टेस्ट के लिए नंबर (10 अंक)"
            inputType = InputType.TYPE_CLASS_PHONE
        }

        val testBtn = Button(this).apply {
            text = "टेस्ट मैसेज भेजें"
            setOnClickListener {
                val n = testInput.text.toString().trim()
                if (n.isEmpty()) {
                    Toast.makeText(this@MainActivity, "पहले नंबर लिखें", Toast.LENGTH_SHORT).show()
                } else {
                    prefs.edit().putString(KEY_MESSAGE, input.text.toString()).apply()
                    WhatsAppSendService.sendTo(this@MainActivity, n)
                }
            }
        }

        debugView = TextView(this).apply {
            textSize = 13f
            setTextIsSelectable(true)
        }

        root.addView(title)
        root.addView(input)
        root.addView(saveBtn)
        root.addView(waBtn)
        root.addView(permBtn)
        root.addView(accBtn)
        root.addView(batBtn)
        root.addView(overlayBtn)
        root.addView(testInput)
        root.addView(testBtn)
        root.addView(debugView)

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        debugView.text = "आख़िरी स्थिति:\n" +
            (prefs.getString(KEY_DEBUG, "अभी कोई कोशिश नहीं हुई") ?: "")
    }

    private fun askPermissions() {
        val needed = mutableListOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CALL_LOG
        )
        if (Build.VERSION.SDK_INT >= 33) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 1)
        } else {
            Toast.makeText(this, "परमिशन पहले से मिली हुई है", Toast.LENGTH_SHORT).show()
        }
    }
}
