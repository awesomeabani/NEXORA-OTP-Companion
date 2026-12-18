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
import android.widget.PopupMenu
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

class MainActivity:Activity(){
 private lateinit var url:EditText;private lateinit var token:EditText;private lateinit var urlLabel:TextView;private lateinit var tokenLabel:TextView;private lateinit var status:TextView;private lateinit var testButton:Button;private lateinit var saveButton:Button;private lateinit var smsButton:Button;private lateinit var menuButton:TextView
 private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);val navy=Color.rgb(7,14,30);window.statusBarColor=navy;window.navigationBarColor=navy;window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);WindowCompat.setDecorFitsSystemWindows(window,false)
  val scroll=ScrollView(this).apply{isFillViewport=true;setBackgroundColor(navy)};val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(dp(24),dp(12),dp(24),dp(20));setBackgroundColor(navy)}
  fun label(t:String):TextView{val v=TextView(this).apply{text=t;textSize=13f;gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER;setTextColor(Color.rgb(80,205,255));setPadding(0,dp(12),0,dp(4))};root.addView(v,LinearLayout.LayoutParams(-1,-2));return v}
  fun field(h:String,secret:Boolean=false):EditText{val v=EditText(this).apply{hint=h;textSize=16f;gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER;setTextColor(Color.WHITE);setHintTextColor(Color.GRAY);setSingleLine(true);setPadding(dp(8),dp(8),dp(8),dp(8));setBackgroundTintList(ColorStateList.valueOf(Color.rgb(30,170,230)));if(secret)inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD};root.addView(v,LinearLayout.LayoutParams(-1,-2));return v}
  fun button(t:String,action:()->Unit):Button{val b=Button(this).apply{text=t;isAllCaps=false;setOnClickListener{action()}};root.addView(b,LinearLayout.LayoutParams(-1,dp(52)).apply{topMargin=dp(10)});return b}
  val header=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL};header.addView(TextView(this).apply{text="NEXORA OTP COMPANION";textSize=20f;setTextColor(Color.WHITE)},LinearLayout.LayoutParams(0,dp(52),1f));menuButton=TextView(this).apply{text="⋮";textSize=30f;gravity=Gravity.CENTER;setTextColor(Color.WHITE);setPadding(dp(12),0,dp(12),0);setOnClickListener{showMenu()}};header.addView(menuButton,LinearLayout.LayoutParams(dp(48),dp(52)));root.addView(header)
  urlLabel=label("CLOUDFLARE WORKER URL");url=field("https://your-worker.workers.dev");tokenLabel=label("WORKER API TOKEN");token=field("Application token",true)
  status=TextView(this).apply{textSize=14f;gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER;setTextColor(Color.YELLOW);setPadding(0,dp(14),0,0)};root.addView(status,LinearLayout.LayoutParams(-1,-2))
  testButton=button("TEST CONNECTION") {verifyAndSave()};saveButton=button("SAVE SETTINGS") {verifyAndSave()};smsButton=button("ENABLE SMS FILTER"){enableSms()}
  scroll.addView(root,ViewGroup.LayoutParams(-1,-1));ViewCompat.setOnApplyWindowInsetsListener(scroll){v,i->val b=i.getInsets(WindowInsetsCompat.Type.systemBars());v.setPadding(dp(16),b.top+dp(8),dp(16),b.bottom+dp(8));i};setContentView(scroll);ViewCompat.requestApplyInsets(scroll)
  val c=Config.load(this);url.setText(c.workerUrl);token.setText(c.token);applyLock(c.verified);status.text=if(c.verified)"Worker authenticated • Settings locked" else "Not authenticated"
 }
 private fun verifyAndSave(){val c=Config(url.text.toString().trim().trimEnd('/'),token.text.toString().trim(),false);if(!c.workerUrl.startsWith("https://")||c.token.length<32){status.text="Enter HTTPS Worker URL and API Token (minimum 32 characters).";status.setTextColor(Color.RED);return};testButton.isEnabled=false;saveButton.isEnabled=false;status.text="Checking Worker and API Token…";status.setTextColor(Color.CYAN)
  Thread{var ok=false;var msg="Connection failed. Check URL and token.";try{val conn=URL(c.workerUrl+"/health/auth").openConnection() as HttpURLConnection;conn.requestMethod="GET";conn.connectTimeout=10000;conn.readTimeout=10000;conn.setRequestProperty("Authorization","Bearer ${c.token}");val code=conn.responseCode;val stream=if(code in 200..299)conn.inputStream else conn.errorStream;val text=stream?.bufferedReader()?.use{it.readText()}?:"";val j=runCatching{JSONObject(text)}.getOrNull();ok=code==200&&j?.optBoolean("ok",false)==true&&j.optBoolean("authenticated",false);msg=when{ok->"Worker connected • Token verified • Settings locked";code==401->"API Token incorrect";code==404->"Authentication endpoint not found";else->"Worker HTTP $code"};conn.disconnect()}catch(_:Exception){msg="Connection error. Check internet and Worker URL."};runOnUiThread{testButton.isEnabled=true;saveButton.isEnabled=true;if(ok){Config.save(this,c.copy(verified=true));applyLock(true);status.setTextColor(Color.GREEN)}else{Config.setVerified(this,false);applyLock(false);status.setTextColor(Color.RED)};status.text=msg}}.start()
 }
 private fun applyLock(locked:Boolean){val v=if(locked)View.GONE else View.VISIBLE;urlLabel.visibility=v;url.visibility=v;tokenLabel.visibility=v;token.visibility=v;url.isEnabled=!locked;token.isEnabled=!locked;testButton.isEnabled=!locked;saveButton.isEnabled=!locked;smsButton.isEnabled=locked}
 private fun showMenu(){val m=PopupMenu(this,menuButton);if(Config.load(this).verified)m.menu.add("Unblock Settings").setOnMenuItemClickListener{Config.setVerified(this,false);applyLock(false);status.text="Settings unlocked. Verify and save after editing.";status.setTextColor(Color.YELLOW);true}else m.menu.add("Settings already unlocked").isEnabled=false;m.show()}
 private fun enableSms(){if(!Config.load(this).verified){status.text="Authenticate Worker before enabling SMS";return};if(ContextCompat.checkSelfPermission(this,Manifest.permission.RECEIVE_SMS)!=PackageManager.PERMISSION_GRANTED)ActivityCompat.requestPermissions(this,arrayOf(Manifest.permission.RECEIVE_SMS),101)else{status.text="SMS permission granted • Worker authenticated";scheduleKeepalive()}}
 override fun onRequestPermissionsResult(r:Int,p:Array<out String>,g:IntArray){super.onRequestPermissionsResult(r,p,g);if(r==101&&g.isNotEmpty()&&g[0]==PackageManager.PERMISSION_GRANTED){status.text="SMS permission granted";scheduleKeepalive()}else if(r==101)status.text="SMS permission denied"}
 private fun scheduleKeepalive(){val req=PeriodicWorkRequestBuilder<RelayWorker>(15,TimeUnit.MINUTES).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build();WorkManager.getInstance(this).enqueueUniquePeriodicWork("nexora-periodic-check",ExistingPeriodicWorkPolicy.KEEP,req)}
}
