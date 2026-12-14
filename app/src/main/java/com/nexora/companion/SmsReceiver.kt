package com.nexora.companion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.ExistingWorkPolicy
import java.security.MessageDigest

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        val body = messages.joinToString(" ") { it.messageBody ?: "" }
        // Strict filter: IVAC must occur in the SMS, case-insensitive.
        if (!body.contains("IVAC", ignoreCase = true)) return

        // Accept exactly six English number-words, separated by underscores or whitespace.
        val match = Regex("(?i)(?<![A-Za-z])((?:zero|one|two|three|four|five|six|seven|eight|nine)(?:[_\\s]+(?:zero|one|two|three|four|five|six|seven|eight|nine)){5})(?![A-Za-z])")
            .find(body) ?: return
        val words = match.groupValues[1].split(Regex("[_\\s]+"))
        if (words.size != 6) return
        val map = mapOf("zero" to '0',"one" to '1',"two" to '2',"three" to '3',"four" to '4',
            "five" to '5',"six" to '6',"seven" to '7',"eight" to '8',"nine" to '9')
        val digits = StringBuilder()

for (word in words) {
    val digit = map[word.lowercase()] ?: return
    digits.append(digit)
}

val otp = digits.toString()
        val cfg=Config.load(context)
        if (cfg.workerUrl.isBlank() || cfg.phone.isBlank() || cfg.pairCode.isBlank()) return

        // Persistent duplicate key is scoped to the configured phone/pair and OTP.
        val key = sha256("${cfg.phone}|${cfg.pairCode}|$otp")
        val store=Store(context)
        if (store.alreadySent(key)) return
        store.enqueue(otp)
        val request=OneTimeWorkRequestBuilder<RelayWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("nexora-otp-relay", ExistingWorkPolicy.KEEP, request)
    }
    private fun sha256(s:String)=MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
