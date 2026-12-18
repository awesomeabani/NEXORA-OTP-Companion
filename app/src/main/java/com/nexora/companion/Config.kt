package com.nexora.companion

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.HttpsURLConnection

data class Config(val origin: String, val token: String) {
    init {
        require(Regex("""https://nexora-suite\.[a-z0-9-]{1,63}\.workers\.dev""").matches(origin))
        require(Regex("[A-Za-z0-9_-]{32,128}").matches(token))
    }

    private fun sign(message: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(token.toByteArray(), "HmacSHA256"))
        return mac.doFinal(message.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun verify(): Boolean {
        val challenge = "$origin/v1/check|${System.currentTimeMillis()/1000}|${UUID.randomUUID()}"
        val http = URL("$origin/v1/check").openConnection() as HttpsURLConnection
        return try {
            http.instanceFollowRedirects = false
            http.connectTimeout = 8000
            http.readTimeout = 8000
            http.useCaches = false
            http.setRequestProperty("X-Nexora", challenge)
            http.setRequestProperty("X-Proof", sign("test|$challenge"))
            http.responseCode == 204 && MessageDigest.isEqual(
                sign("ok|$challenge").toByteArray(), http.getHeaderField("X-Proof").orEmpty().toByteArray())
        } finally { http.disconnect() }
    }
}

class Vault(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "suite.bin"))
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "suite.settings"
        return store.getKey(alias, null) as? SecretKey ?: KeyGenerator.getInstance("AES","AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").setKeySize(256).build())
            generateKey()
        }
    }
    fun save(config: Config) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.iv + cipher.doFinal((config.origin+"\n"+config.token).toByteArray())
        val stream = file.startWrite()
        try {
            stream.write(sealed)
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
        check(load() == config)
    }
    fun load(): Config? {
        if (!file.baseFile.exists()) return null
        val bytes = file.readFully()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        val parts = cipher.doFinal(bytes,12,bytes.size-12).decodeToString().split('\n')
        return Config(parts[0], parts[1])
    }
}
