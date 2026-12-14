package com.nexora.companion

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.content.ContentValues

class Store(ctx: Context) : SQLiteOpenHelper(ctx, "nexora.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE queue(id INTEGER PRIMARY KEY AUTOINCREMENT, otp TEXT NOT NULL, created INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'PENDING')")
        db.execSQL("CREATE TABLE sent(otp_hash TEXT PRIMARY KEY, sent_at INTEGER NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    fun alreadySent(hash: String): Boolean = readableDatabase.rawQuery("SELECT 1 FROM sent WHERE otp_hash=?", arrayOf(hash)).use { it.moveToFirst() }
    fun markSent(hash: String) { writableDatabase.insertWithOnConflict("sent", null, ContentValues().apply {
        put("otp_hash", hash); put("sent_at", System.currentTimeMillis())
    }, SQLiteDatabase.CONFLICT_IGNORE) }
    fun enqueue(otp: String) { writableDatabase.insert("queue", null, ContentValues().apply {
        put("otp", otp); put("created", System.currentTimeMillis()); put("status", "PENDING")
    }) }
    fun pending(): List<Pair<Long,String>> {
        val out=mutableListOf<Pair<Long,String>>()
        readableDatabase.rawQuery("SELECT id,otp FROM queue WHERE status='PENDING' ORDER BY id", null).use { c ->
            while(c.moveToNext()) out += c.getLong(0) to c.getString(1)
        }; return out
    }
    fun markDone(id: Long) { writableDatabase.execSQL("UPDATE queue SET status='SENT' WHERE id=?", arrayOf(id)) }
    fun remove(id: Long) { writableDatabase.delete("queue","id=?", arrayOf(id.toString())) }
}
