package com.nexora.companion

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class RelayWorker(ctx:Context,params:WorkerParameters):CoroutineWorker(ctx,params){
 override suspend fun doWork():Result{
  val cfg=Config.load(applicationContext);if(!cfg.verified||cfg.workerUrl.isBlank()||cfg.token.isBlank())return Result.failure()
  val store=Store(applicationContext)
  for((id,otp,hash) in store.pending()){
   var conn:HttpURLConnection?=null
   try{
    conn=(URL(cfg.workerUrl.trimEnd('/')+"/v1/otp/push").openConnection() as HttpURLConnection).apply{requestMethod="POST";connectTimeout=8000;readTimeout=8000;doOutput=true;setRequestProperty("Content-Type","application/json");setRequestProperty("Authorization","Bearer ${cfg.token}")}
    val body=JSONObject().put("otp",otp).put("idempotencyKey",hash).toString()
    conn.outputStream.use{it.write(body.toByteArray(Charsets.UTF_8))}
    val code=conn.responseCode;val stream=if(code in 200..299)conn.inputStream else conn.errorStream;val text=stream?.bufferedReader()?.use{it.readText()}?:"";val j=runCatching{JSONObject(text)}.getOrNull()
    if(code in 200..299&&j?.optBoolean("accepted",false)==true){store.markSent(hash,id)}
    else if(code==401||code==403){Config.setVerified(applicationContext,false);return Result.failure()}
    else if(code==400){store.remove(id)}
    else return Result.retry()
   }catch(_:Exception){return Result.retry()}finally{conn?.disconnect()}
  }
  return Result.success()
 }
}
