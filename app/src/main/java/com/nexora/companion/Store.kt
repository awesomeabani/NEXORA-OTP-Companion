package com.nexora.companion

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class Store(ctx: Context) : SQLiteOpenHelper(ctx, "nexora.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE queue(id INTEGER PRIMARY KEY AUTOINCREMENT, otp TEXT NOT NULL, otp_hash TEXT NOT NULL UNIQUE, created INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'PENDING')")
        db.execSQL("CREATE TABLE sent(otp_hash TEXT PRIMARY KEY, sent_at INTEGER NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE queue ADD COLUMN otp_hash TEXT")
            val rows=mutableListOf<Pair<Long,String>>()
            db.rawQuery("SELECT id,otp FROM queue ORDER BY id",null).use { c -> while(c.moveToNext()) rows += c.getLong(0) to c.getString(1) }
            val seen=HashSet<String>()
            for ((id,otp) in rows) { val h=otpHash(otp); if(!seen.add(h)) db.delete("queue","id=?",arrayOf(id.toString())) else db.execSQL("UPDATE queue SET otp_hash=? WHERE id=?",arrayOf(h,id)) }
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS queue_otp_hash_unique ON queue(otp_hash)")
        }
    }
    fun enqueueIfNew(otp:String,hash:String):Boolean {
        val db=writableDatabase; db.beginTransaction()
        try {
            val sent=db.rawQuery("SELECT 1 FROM sent WHERE otp_hash=?",arrayOf(hash)).use{it.moveToFirst()}
            val queued=db.rawQuery("SELECT 1 FROM queue WHERE otp_hash=?",arrayOf(hash)).use{it.moveToFirst()}
            if(sent||queued){db.setTransactionSuccessful();return false}
            val v=ContentValues().apply{put("otp",otp);put("otp_hash",hash);put("created",System.currentTimeMillis());put("status","PENDING")}
            val id=db.insertWithOnConflict("queue",null,v,SQLiteDatabase.CONFLICT_IGNORE)
            db.setTransactionSuccessful();return id!=-1L
        } finally { db.endTransaction() }
    }
    fun pending():List<Triple<Long,String,String>> { val a=mutableListOf<Triple<Long,String,String>>(); readableDatabase.rawQuery("SELECT id,otp,otp_hash FROM queue WHERE status='PENDING' ORDER BY id",null).use{c->while(c.moveToNext())a+=Triple(c.getLong(0),c.getString(1),c.getString(2))};return a }
    fun markSent(hash:String,id:Long){val db=writableDatabase;db.beginTransaction();try{db.insertWithOnConflict("sent",null,ContentValues().apply{put("otp_hash",hash);put("sent_at",System.currentTimeMillis())},SQLiteDatabase.CONFLICT_IGNORE);db.execSQL("UPDATE queue SET status='SENT' WHERE id=?",arrayOf(id));db.setTransactionSuccessful()}finally{db.endTransaction()}}
    fun remove(id:Long){writableDatabase.delete("queue","id=?",arrayOf(id.toString()))}
    private fun otpHash(otp:String)=java.security.MessageDigest.getInstance("SHA-256").digest(otp.toByteArray()).joinToString(""){"%02x".format(it)}
}
