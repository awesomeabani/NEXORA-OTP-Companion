package com.nexora.companion

import android.Manifest
import android.app.Activity
import android.os.Bundle
import android.widget.*
import android.view.ViewGroup
import android.graphics.Color
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private lateinit var url: EditText; private lateinit var token: EditText
    private lateinit var phone: EditText; private lateinit var pair: EditText
    private lateinit var status: TextView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor=Color.rgb(7,14,30); window.navigationBarColor=Color.rgb(7,14,30)
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(32,36,32,24); setBackgroundColor(Color.rgb(7,14,30)) }
        fun label(s:String) { root.addView(TextView(this).apply { text=s; textSize=13f; setTextColor(Color.rgb(80,205,255)); setPadding(0,14,0,5) }) }
        fun field(hint:String, secret:Boolean=false):EditText {
            val e=EditText(this).apply { this.hint=hint; textSize=15f; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY); setSingleLine(true); setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(30,170,230)))
                if(secret) inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
            root.addView(e, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT)); return e
        }
        root.addView(TextView(this).apply { text="NEXORA OTP COMPANION"; textSize=22f; setTextColor(Color.WHITE); setPadding(0,0,0,18) })
        label("CLOUDFLARE WORKER URL"); url=field("https://your-worker.workers.dev")
        label("WORKER API TOKEN"); token=field("Application token",true)
        label("PHONE NUMBER"); phone=field("8801XXXXXXXXX")
        label("PAIR CODE"); pair=field("ABCD-1234")
        val c=Config.load(this); url.setText(c.workerUrl); token.setText(c.token); phone.setText(c.phone); pair.setText(c.pairCode)
        val save=Button(this).apply { text="SAVE SETTINGS"; setOnClickListener {
            Config.save(this@MainActivity,Config(url.text.toString(),token.text.toString(),phone.text.toString(),pair.text.toString()))
            status.text="Settings saved"
        } }; root.addView(save)
        val test=Button(this).apply { text="ENABLE SMS FILTER"; setOnClickListener {
            if(ContextCompat.checkSelfPermission(this@MainActivity,Manifest.permission.RECEIVE_SMS)!=PackageManager.PERMISSION_GRANTED)
                ActivityCompat.requestPermissions(this@MainActivity,arrayOf(Manifest.permission.RECEIVE_SMS),101)
            else { status.text="SMS filter permission granted"; scheduleKeepalive() }
        } }; root.addView(test)
        status=TextView(this).apply { text="Not configured"; textSize=13f; setTextColor(Color.GREEN); setPadding(0,18,0,0) }; root.addView(status)
        setContentView(ScrollView(this).apply { addView(root) })
    }
    private fun scheduleKeepalive() {
        val req=PeriodicWorkRequestBuilder<RelayWorker>(15,TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("nexora-periodic-check",ExistingPeriodicWorkPolicy.KEEP,req)
    }
}
