package com.nexora.companion

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class RelayWorker(ctx: Context, params: WorkerParameters): CoroutineWorker(ctx,params) {
    override suspend fun doWork(): Result {
        val cfg=Config.load(applicationContext)
        if(cfg.workerUrl.isBlank() || cfg.phone.isBlank() || cfg.pairCode.isBlank()) return Result.failure()
        val store=Store(applicationContext)
        for ((id,otp) in store.pending()) {
            try {
                val conn=(URL(cfg.workerUrl.trimEnd('/')+"/v1/otp/push").openConnection() as HttpURLConnection)
                conn.requestMethod="POST"; conn.connectTimeout=15000; conn.readTimeout=15000
                conn.doOutput=true
                conn.setRequestProperty("Content-Type","application/json")
                if(cfg.token.isNotBlank()) conn.setRequestProperty("Authorization","Bearer ${cfg.token}")
                val body=JSONObject().put("phone",cfg.phone).put("pairCode",cfg.pairCode).put("otp",otp).toString()
                conn.outputStream.use { it.write(body.toByteArray()) }
                val code=conn.responseCode
                val stream=if(code in 200..299) conn.inputStream else conn.errorStream
                val text=stream?.bufferedReader()?.use { it.readText() } ?: ""
                val obj=runCatching { JSONObject(text) }.getOrNull()
                if(code in 200..299 && obj?.optBoolean("accepted",false)==true) {
                    val hash=MessageDigest.getInstance("SHA-256").digest("${cfg.phone}|${cfg.pairCode}|$otp".toByteArray()).joinToString("") { "%02x".format(it) }
                    store.markSent(hash); store.markDone(id)
                } else if(code==401 || code==400) {
                    store.remove(id); // configuration/invalid payload should not loop forever
                } else {
                    conn.disconnect(); return Result.retry()
                }
                conn.disconnect()
            } catch (_: Exception) { return Result.retry() }
        }
        return Result.success()
    }
}
