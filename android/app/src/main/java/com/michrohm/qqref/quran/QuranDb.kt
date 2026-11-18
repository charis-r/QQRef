package com.michrohm.qqref.quran

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Build
import java.io.File

/**
 * Access to the shared quran.db.
 *
 * Why the copy: an APK is a zip file. Android's SQLite can only open a real file on disk,
 * so on first run (and after every app install/update) the bundled asset is copied to
 * the app's private databases/ folder. It is then opened READ-ONLY: the app never writes
 * to quran.db, so a new build can replace it at any time without losing anything.
 *
 * User data (bookmarks) lives in a separate database, see [UserDb], for the same reason.
 */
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

    /** Copy the asset when missing, or when the APK is newer than the copy we made. */
    private fun ensureCopied(context: Context, file: File) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val apkStamp = apkUpdateTime(context)
        if (file.exists() && prefs.getLong(KEY_STAMP, -1L) == apkStamp) return

        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        context.assets.open(ASSET).use { input ->
            tmp.outputStream().use { output -> input.copyTo(output, 1 shl 16) }
        }
        // Drop any stale journal files from a previous copy, then swap in atomically.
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

/**
 * Writable per-user database (bookmarks). Same table layout as the `bookmark` table the
 * desktop ports create inside quran.db, so data can be moved between them later.
 */
class UserDb(context: Context) : SQLiteOpenHelper(context.applicationContext, "userdata.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE bookmark (surahid INTEGER NOT NULL, ayahnumber INTEGER NOT NULL, " +
                "description TEXT, PRIMARY KEY (surahid, ayahnumber))"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    data class Row(val surahId: Int, val ayahNumber: Int, val description: String)

    fun all(): List<Row> = readableDatabase.rawQuery(
        "SELECT surahid, ayahnumber, description FROM bookmark ORDER BY rowid", null
    ).use { c ->
        val out = ArrayList<Row>(c.count)
        while (c.moveToNext()) out.add(Row(c.getInt(0), c.getInt(1), c.getString(2) ?: ""))
        out
    }

    fun isEmpty(): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM bookmark LIMIT 1", null).use { !it.moveToFirst() }

    /** @return false when the ayah is already bookmarked. */
    fun insert(s: Int, a: Int, desc: String): Boolean {
        val v = ContentValues().apply {
            put("surahid", s); put("ayahnumber", a); put("description", desc)
        }
        return writableDatabase.insertWithOnConflict("bookmark", null, v, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    fun update(s: Int, a: Int, desc: String): Boolean {
        val v = ContentValues().apply { put("description", desc) }
        return writableDatabase.update(
            "bookmark", v, "surahid=? AND ayahnumber=?", arrayOf(s.toString(), a.toString())
        ) > 0
    }

    fun delete(s: Int, a: Int) {
        writableDatabase.delete("bookmark", "surahid=? AND ayahnumber=?", arrayOf(s.toString(), a.toString()))
    }

    fun clear() {
        writableDatabase.delete("bookmark", null, null)
    }
}
