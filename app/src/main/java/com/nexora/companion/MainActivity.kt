package com.nexora.companion

import android.Manifest
import android.app.Activity
import android.os.Bundle
import android.widget.*
import android.view.View
import android.view.ViewGroup
import android.view.Gravity
import android.graphics.Color
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.view.WindowManager
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.work.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private lateinit var url: EditText
    private lateinit var token: EditText
    private lateinit var phone: EditText
    private lateinit var pair: EditText
    private lateinit var status: TextView
    private lateinit var testButton: Button
    private lateinit var saveButton: Button
    private lateinit var unlockButton: Button
    private lateinit var smsButton: Button

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val navy = Color.rgb(7, 14, 30)
        window.statusBarColor = navy
        window.navigationBarColor = navy
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(navy)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(20), dp(24), dp(20))
            setBackgroundColor(navy)
        }
        fun label(s: String) {
            root.addView(TextView(this).apply {
                text = s; textSize = 13f; gravity = Gravity.CENTER
                textAlignment = View.TEXT_ALIGNMENT_CENTER
                setTextColor(Color.rgb(80, 205, 255))
                setPadding(0, dp(12), 0, dp(4))
            }, LinearLayout.LayoutParams(-1, -2))
        }
        fun field(h: String, secret: Boolean = false): EditText {
            val e = EditText(this).apply {
                hint = h; textSize = 16f; gravity = Gravity.CENTER
                textAlignment = View.TEXT_ALIGNMENT_CENTER
                setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
                setSingleLine(true); setPadding(dp(8), dp(8), dp(8), dp(8))
                setBackgroundTintList(ColorStateList.valueOf(Color.rgb(30, 170, 230)))
                if (secret) inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            root.addView(e, LinearLayout.LayoutParams(-1, -2))
            return e
        }
        fun button(s: String, action: () -> Unit): Button {
            val b = Button(this).apply { text = s; isAllCaps = false; setOnClickListener { action() } }
            root.addView(b, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(10) })
            return b
        }

        root.addView(TextView(this).apply {
            text = "NEXORA OTP COMPANION"; textSize = 22f
            gravity = Gravity.CENTER; textAlignment = View.TEXT_ALIGNMENT_CENTER
            setTextColor(Color.WHITE); setPadding(0, 0, 0, dp(12))
        }, LinearLayout.LayoutParams(-1, -2))
        label("CLOUDFLARE WORKER URL"); url = field("https://your-worker.workers.dev")
        label("WORKER API TOKEN"); token = field("Application token", true)
        label("PHONE NUMBER"); phone = field("8801XXXXXXXXX")
        label("PAIR CODE"); pair = field("ABCD-1234")
        status = TextView(this).apply {
            textSize = 14f; gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            setTextColor(Color.YELLOW); setPadding(0, dp(14), 0, 0)
        }
        root.addView(status, LinearLayout.LayoutParams(-1, -2))
        testButton = button("TEST CONNECTION & LOCK") { verifyWorker() }
        saveButton = button("SAVE SETTINGS") { saveDraft() }
        unlockButton = button("UNLOCK SETTINGS") { unlock() }
        smsButton = button("ENABLE SMS FILTER") { enableSms() }

        scroll.addView(root, ViewGroup.LayoutParams(-1, -1))
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(dp(16), bars.top + dp(8), dp(16), bars.bottom + dp(8))
            insets
        }
        setContentView(scroll)
        ViewCompat.requestApplyInsets(scroll)

        val c = Config.load(this)
        url.setText(c.workerUrl); token.setText(c.token)
        phone.setText(c.phone); pair.setText(c.pairCode)
        applyLock(c.verified)
        status.text = if (c.verified) "Worker authenticated • Settings locked" else "Not authenticated"
    }

    private fun current() = Config(
        url.text.toString().trim().trimEnd('/'), token.text.toString().trim(),
        phone.text.toString().filter(Char::isDigit), pair.text.toString().trim(), false
    )

    private fun saveDraft() {
        Config.save(this, current())
        applyLock(false)
        status.text = "Saved. Verify Worker and Token before enabling SMS."
        status.setTextColor(Color.YELLOW)
    }

    private fun verifyWorker() {
        val c = current()
        if (!c.workerUrl.startsWith("https://") || c.token.length < 32 ||
            c.phone.length !in 8..15 || c.pairCode.filter { it.isLetterOrDigit() }.length !in 8..32) {
            status.text = "Check HTTPS URL, token (min 32 chars), phone and pair code."
            status.setTextColor(Color.RED); return
        }
        testButton.isEnabled = false
        status.text = "Checking Worker and API Token..."
        status.setTextColor(Color.CYAN)
        Thread {
            var ok = false
            var message = "Connection failed. Check internet, URL and token."
            try {
                val conn = URL(c.workerUrl + "/health/auth").openConnection() as HttpURLConnection
                conn.requestMethod = "GET"; conn.connectTimeout = 12000; conn.readTimeout = 12000
                conn.setRequestProperty("Authorization", "Bearer ${c.token}")
                conn.setRequestProperty("Accept", "application/json")
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
                val j = runCatching { JSONObject(body) }.getOrNull()
                ok = code == 200 && j?.optBoolean("ok", false) == true &&
                    j.optBoolean("authenticated", false)
                message = when {
                    ok -> "Worker connected • Token verified • Settings locked"
                    code == 401 -> "Authentication failed: token does not match."
                    code == 404 -> "Health endpoint not found. Deploy Worker code."
                    else -> "Worker response HTTP $code; verification unsuccessful."
                }
                conn.disconnect()
            } catch (_: Exception) { message = "Connection error. Check internet and Worker URL." }
            runOnUiThread {
                testButton.isEnabled = true
                if (ok) {
                    Config.save(this, c.copy(verified = true))
                    applyLock(true); status.setTextColor(Color.GREEN)
                } else {
                    Config.setVerified(this, false)
                    applyLock(false); status.setTextColor(Color.RED)
                }
                status.text = message
            }
        }.start()
    }

    private fun applyLock(locked: Boolean) {
        url.isEnabled = !locked; token.isEnabled = !locked
        phone.isEnabled = !locked; pair.isEnabled = !locked
        saveButton.isEnabled = !locked; testButton.isEnabled = !locked
        unlockButton.isEnabled = locked; smsButton.isEnabled = locked
    }

    private fun unlock() {
        Config.setVerified(this, false); applyLock(false)
        status.text = "Unlocked. Verify again after editing."
        status.setTextColor(Color.YELLOW)
    }

    private fun enableSms() {
        if (!Config.load(this).verified) {
            status.text = "Authenticate Worker before enabling SMS."
            status.setTextColor(Color.RED); return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECEIVE_SMS), 101)
        } else {
            status.text = "SMS permission granted • Worker authenticated"
            status.setTextColor(Color.GREEN); scheduleKeepalive()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>,
        grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            status.text = "SMS permission granted"; status.setTextColor(Color.GREEN); scheduleKeepalive()
        } else if (requestCode == 101) {
            status.text = "SMS permission denied"; status.setTextColor(Color.RED)
        }
    }

    private fun scheduleKeepalive() {
        val req = PeriodicWorkRequestBuilder<RelayWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "nexora-periodic-check", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
