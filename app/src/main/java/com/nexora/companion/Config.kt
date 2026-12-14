package com.nexora.companion

import android.content.Context

data class Config(val workerUrl:String, val token:String, val phone:String, val pairCode:String) {
    companion object {
        fun load(ctx: Context): Config {
            val p=ctx.getSharedPreferences("nexora", Context.MODE_PRIVATE)
            return Config(p.getString("url","") ?: "", p.getString("token","") ?: "",
                p.getString("phone","") ?: "", p.getString("pair","") ?: "")
        }
        fun save(ctx: Context, c: Config) {
            ctx.getSharedPreferences("nexora", Context.MODE_PRIVATE).edit()
                .putString("url",c.workerUrl.trim().trimEnd('/')).putString("token",c.token.trim())
                .putString("phone",c.phone.filter(Char::isDigit)).putString("pair",c.pairCode.trim()).apply()
        }
    }
}
