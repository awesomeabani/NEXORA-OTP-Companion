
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
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private lateinit var url: EditText
    private lateinit var token: EditText
    private lateinit var phone: EditText
    private lateinit var pair: EditText
    private lateinit var status: TextView

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val navy = Color.rgb(7, 14, 30)
        window.statusBarColor = navy
        window.navigationBarColor = navy
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setBackgroundColor(navy)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(20), dp(24), dp(20))
            setBackgroundColor(navy)
        }

        fun label(value: String) {
            root.addView(TextView(this).apply {
                text = value
                textSize = 13f
                gravity = Gravity.CENTER
                textAlignment = View.TEXT_ALIGNMENT_CENTER
                setTextColor(Color.rgb(80, 205, 255))
                setPadding(0, dp(12), 0, dp(4))
            }, LinearLayout.LayoutParams(
                -1, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }

        fun field(hintText: String, secret: Boolean = false): EditText {
            val edit = EditText(this).apply {
                hint = hintText
                textSize = 16f
                gravity = Gravity.CENTER
                textAlignment = View.TEXT_ALIGNMENT_CENTER
                setTextColor(Color.WHITE)
                setHintTextColor(Color.GRAY)
                setSingleLine(true)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                setBackgroundTintList(
                    ColorStateList.valueOf(Color.rgb(30, 170, 230))
                )
                if (secret) {
                    inputType = android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                }
            }
            root.addView(edit, LinearLayout.LayoutParams(
                -1, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            return edit
        }

        root.addView(TextView(this).apply {
            text = "NEXORA OTP COMPANION"
            textSize = 22f
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(12))
        }, LinearLayout.LayoutParams(
            -1, ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        label("CLOUDFLARE WORKER URL")
        url = field("https://your-worker.workers.dev")

        label("WORKER API TOKEN")
        token = field("Application token", true)

        label("PHONE NUMBER")
        phone = field("8801XXXXXXXXX")

        label("PAIR CODE")
        pair = field("ABCD-1234")

        val config = Config.load(this)
        url.setText(config.workerUrl)
        token.setText(config.token)
        phone.setText(config.phone)
        pair.setText(config.pairCode)

        val save = Button(this).apply {
            text = "SAVE SETTINGS"
            isAllCaps = false
            setOnClickListener {
                Config.save(
                    this@MainActivity,
                    Config(
                        url.text.toString(),
                        token.text.toString(),
                        phone.text.toString(),
                        pair.text.toString()
                    )
                )
                status.text = "Settings saved"
            }
        }
        root.addView(save, buttonParams())

        val enableSms = Button(this).apply {
            text = "ENABLE SMS FILTER"
            isAllCaps = false
            setOnClickListener {
                if (ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.RECEIVE_SMS
                ) != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(
                        this@MainActivity,
                        arrayOf(Manifest.permission.RECEIVE_SMS),
                        101
                    )
                } else {
                    status.text = "SMS filter permission granted"
                    scheduleKeepalive()
                }
            }
        }
        root.addView(enableSms, buttonParams())

        status = TextView(this).apply {
            text = "Not configured"
            textSize = 13f
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            setTextColor(Color.GREEN)
            setPadding(0, dp(14), 0, 0)
        }
        root.addView(status, LinearLayout.LayoutParams(
            -1, ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        scroll.addView(root, ScrollView.LayoutParams(-1, -1))

        ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars()
            )
            view.setPadding(
                dp(16),
                bars.top + dp(8),
                dp(16),
                bars.bottom + dp(8)
            )
            insets
        }

        setContentView(scroll)
        ViewCompat.requestApplyInsets(scroll)
    }

    private fun buttonParams() =
        LinearLayout.LayoutParams(-1, dp(52)).apply {
            topMargin = dp(12)
        }

    private fun scheduleKeepalive() {
        val request =
            PeriodicWorkRequestBuilder<RelayWorker>(
                15, TimeUnit.MINUTES
            ).setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            ).build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "nexora-periodic-check",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
