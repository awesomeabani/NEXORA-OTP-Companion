package com.nexora.companion

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.*
import android.widget.*
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val navy = Color.rgb(7,14,30)
        window.statusBarColor = navy
        window.navigationBarColor = navy
        val scroll = ScrollView(this).apply { isFillViewport = true; setBackgroundColor(navy) }
        scroll.setOnApplyWindowInsetsListener { v, i ->
            v.setPadding(0,i.systemWindowInsetTop,0,i.systemWindowInsetBottom)
            i
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24),dp(12),dp(24),dp(20))
        }
        scroll.addView(root)
        setContentView(scroll)
        fun <T:View> add(v:T):T {
            root.addView(v,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(10) })
            return v
        }
        fun label(value:String) = add(TextView(this).apply {
            text=value; gravity=Gravity.CENTER; textSize=13f; setTextColor(Color.rgb(80,205,255))
        })
        fun field(value:String) = add(EditText(this).apply {
            hint=value; gravity=Gravity.CENTER; setSingleLine(); isSaveEnabled=false
            importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO
            setTextColor(Color.WHITE)
            backgroundTintList=android.content.res.ColorStateList.valueOf(Color.rgb(30,170,230))
        })
        val menu = label("⋮").apply {
            textSize=32f; gravity=Gravity.END; contentDescription="Menu"; minHeight=dp(48)
        }
        label("NEXORA COMPANION").apply { textSize=22f; setTextColor(Color.WHITE) }
        val urlLabel=label("CLOUDFLARE WORKER URL")
        val url=field("https://nexora-suite.your-name.workers.dev")
        val tokenLabel=label("WORKER API TOKEN")
        val token=field("Application token").apply {
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val test=add(Button(this).apply { text="Test Connection" })
        val save=add(Button(this).apply { text="Verify & Save" })
        val status=label("")
        val vault=Vault(this)
        var saved=runCatching { vault.load() }.getOrNull()
        var locked=false
        fun display(hide:Boolean) {
            locked=hide
            listOf(urlLabel,url,tokenLabel,token,save).forEach { it.visibility=if(hide) View.GONE else View.VISIBLE }
            url.setText(saved?.origin.orEmpty())
            token.text.clear()
            status.text=if(hide) "Verified • Settings saved" else "Enter your Worker URL and token"
        }
        display(saved!=null)
        menu.setOnClickListener {
            PopupMenu(this,menu).apply {
                this.menu.add("Unblock Settings").setOnMenuItemClickListener { display(false); true }
                show()
            }
        }
        fun verify(write:Boolean) {
            val config=if(locked) saved!! else try {
                Config(url.text.toString().trim().removeSuffix("/"),token.text.toString().trim())
            } catch (_:IllegalArgumentException) {
                status.text="Check Worker URL and token (32–128 characters)"
                return
            }
            val controls=listOf(menu,url,token,test,save)
            controls.forEach { it.isEnabled=false }
            status.text="Checking…"
            thread {
                val result=try {
                    if(!config.verify()) "Verification failed"
                    else if(!write) "Connected"
                    else runCatching { vault.save(config) }.exceptionOrNull()?.let { "Save failed" }
                } catch (_:Exception) { "Connection failed" }
                runOnUiThread {
                    controls.forEach { it.isEnabled=true }
                    if(result==null) { saved=config; display(true) } else status.text=result
                }
            }
        }
        test.setOnClickListener { verify(false) }
        save.setOnClickListener { verify(true) }
    }
}
