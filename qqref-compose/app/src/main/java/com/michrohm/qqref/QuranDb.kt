package com.michrohm.qqref

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Build
import java.io.File

object QuranDb {
    private const val ASSET = "quran.db"
    private const val PREFS = "quran_db"
    private const val KEY_STAMP = "installed_from_apk"

    @Volatile
    private var db: SQLiteDatabase? = null

    fun get(context: Context): SQLiteDatabase {
        db?.let { return it }
        synchronized(this) {
            db?.let { return it }
            val file = context.getDatabasePath(ASSET)
            ensureCopied(context, file)
            val opened = SQLiteDatabase.openDatabase(
                file.path, null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            )
            db = opened
            return opened
        }
    }

    private fun ensureCopied(context: Context, file: File) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val apkStamp = apkUpdateTime(context)
        if (file.exists() && prefs.getLong(KEY_STAMP, -1L) == apkStamp) return

        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        context.assets.open(ASSET).use { input ->
            tmp.outputStream().use { output -> input.copyTo(output, 1 shl 16) }
        }
        File(file.path + "-journal").delete()
        File(file.path + "-wal").delete()
        File(file.path + "-shm").delete()
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
        prefs.edit().putLong(KEY_STAMP, apkStamp).apply()
    }

    private fun apkUpdateTime(context: Context): Long {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0)
        }
        return info.lastUpdateTime
    }
}

class UserDb(context: Context) : SQLiteOpenHelper(context.applicationContext, "userdata.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE bookmark (surahid INTEGER NOT NULL, ayahnumber INTEGER NOT NULL, " +
                "description TEXT, PRIMARY KEY (surahid, ayahnumber))"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun all(): List<Bookmark> = readableDatabase.rawQuery(
        "SELECT surahid, ayahnumber, description FROM bookmark ORDER BY rowid", null
    ).use { c ->
        val out = ArrayList<Bookmark>(c.count)
        while (c.moveToNext()) out.add(Bookmark(c.getInt(0), c.getInt(1), c.getString(2) ?: ""))
        out
    }

    fun isEmpty(): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM bookmark LIMIT 1", null).use { !it.moveToFirst() }

    fun insert(s: Int, a: Int, desc: String): Boolean {
        val v = ContentValues().apply {
            put("surahid", s); put("ayahnumber", a); put("description", desc)
        }
        return writableDatabase.insertWithOnConflict("bookmark", null, v, SQLiteDatabase.CONFLICT_REPLACE) != -1L
    }

    fun update(s: Int, a: Int, desc: String): Boolean {
        val v = ContentValues().apply { put("description", desc) }
        return writableDatabase.update(
            "bookmark", v, "surahid=? AND ayahnumber=?", arrayOf(s.toString(), a.toString())
        ) > 0
    }

    fun delete(s: Int, a: Int) {
        writableDatabase.delete("bookmark", null, null)
    }

    fun deleteOne(s: Int, a: Int) {
        writableDatabase.delete("bookmark", "surahid=? AND ayahnumber=?", arrayOf(s.toString(), a.toString()))
    }

    fun clear() {
        writableDatabase.delete("bookmark", null, null)
    }
}
