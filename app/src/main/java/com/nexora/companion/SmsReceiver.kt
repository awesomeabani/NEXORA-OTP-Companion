package com.nexora.companion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.security.MessageDigest
import java.util.Locale

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val cfg=Config.load(context); if(!cfg.verified || cfg.token.isBlank() || cfg.workerUrl.isBlank()) return
        val body=Telephony.Sms.Intents.getMessagesFromIntent(intent).joinToString(" "){it.messageBody.orEmpty()}
        if(!body.contains("IVAC",ignoreCase=true)) return
        val otp=extractWordOtp(body) ?: return
        val hash=MessageDigest.getInstance("SHA-256").digest(otp.toByteArray()).joinToString(""){"%02x".format(it)}
        if(!Store(context).enqueueIfNew(otp,hash)) return
        val req=OneTimeWorkRequestBuilder<RelayWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(context).enqueueUniqueWork("nexora-otp-relay",ExistingWorkPolicy.APPEND_OR_REPLACE,req)
    }
    private fun extractWordOtp(message:String):String? {
        val rx=Regex("(?iu)(?<![\\p{L}])(zero|one|two|three|four|five|six|seven|eight|nine)(?![\\p{L}])")
        val m=rx.findAll(message).toList(); if(m.size<6)return null
        val map=mapOf("zero" to '0',"one" to '1',"two" to '2',"three" to '3',"four" to '4',"five" to '5',"six" to '6',"seven" to '7',"eight" to '8',"nine" to '9')
        for(start in 0..m.size-6){val w=m.subList(start,start+6);var ok=true
            for(i in 0 until 5){val sep=message.substring(w[i].range.last+1,w[i+1].range.first);if(sep.isEmpty()||!sep.all{it.isWhitespace()||Character.getType(it).toInt() in 20..30}){ok=false;break}}
            if(!ok)continue
            val before=start>0&&message.substring(m[start-1].range.last+1,w.first().range.first).let{it.isNotEmpty()&&it.all{c->c.isWhitespace()||Character.getType(c).toInt() in 20..30}}
            val after=start+6<m.size&&message.substring(w.last().range.last+1,m[start+6].range.first).let{it.isNotEmpty()&&it.all{c->c.isWhitespace()||Character.getType(c).toInt() in 20..30}}
            if(before||after)continue
            return w.joinToString(""){map[it.value.lowercase(Locale.ROOT)]?.toString()?:return null}
        };return null
    }
}
