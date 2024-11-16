package com.michrohm.qqref.quran

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper


const val DB_NAME = "quran.db"
const val DB_VERSION = 1

class DatabaseHelper : SQLiteOpenHelper {
    val context: Context

    constructor(context: Context) : super(context, DB_NAME, null, DB_VERSION) {
        this.context = context
    }

    override fun onCreate(db: SQLiteDatabase?) {
        val ddl = context.assets.open("createdb.sql").bufferedReader().use { it.readText() }
        val lines = ddl.split(";")
        if (db != null) {
            for (line in lines) {
                if (!line.isBlank()) {
                    try {
                        db.execSQL(line)
                    } catch (ex: Exception) {
                        println(ex.message)
                    }
                }
            }

            //populate suratinfo
            val jsonString1 =
                context.assets.open("daftar_surat.json").bufferedReader().use { it.readText() }
            val suratInfos = SuratInfos.fromJson(jsonString1)
            for (s in suratInfos.data) {
                val nms = s.suratName.replace("'", "''")
                val ttr = s.suratTerjemahan.replace("'", "''")
                val qry =
                    "insert into suratinfo (id, suratname, surattext, suratterjemahan, countayat, juz) values (${s.id},'$nms','${s.suratText}','$ttr',${s.countAyat},${s.juz})"
                db.execSQL(qry)
            }

            //populate quranRoots
            val jsonString =
                context.assets.open("quranRoots2.json").bufferedReader().use { it.readText() }
            val roots = RootWord.fromJson(jsonString)
            for (r in roots) {
                var gmid = r.generalMeaningId?.replace("'", "''")
                val qry =
                    "insert into quranRoots (id, rootletters, generalmeaningindo) values (${r.id},'${r.rootLetters}','${gmid}')"
                db.execSQL(qry)
            }


            //populate ayah
            for (i in 1..114) {
                val jsonString =
                    context.assets.open("${i}a.json").bufferedReader().use { it.readText() }
                val ayats = Ayats.fromJson(jsonString)
                for (a in ayats.data) {
                    val tat = a.translationAyaText.replace("'", "''")
                    val qry =
                        "insert into ayah (id, surahid,ayahnumber,ayahar, translateindo, juzid) values (${a.ayaID},${a.suraID},${a.ayaNumber},'${a.ayaText}','${tat}',${a.juzID})"
                    db.execSQL(qry)

                    //populate word
                    for (w in a.words) {
                        val tindo = w.translateIndo?.replace("'", "''")
                        val rootLettersId = roots.find { it.rootLetters == w.rootLetters }?.id
                        val qry =
                            "insert into word (id, surahid,ayahid,position, rootlettersid,wordar, rootletters, translateindo) values (${w.id},${w.suraID},${a.ayaID},${w.wordPosition},${rootLettersId}, '${w.wordAr}','${w.rootLetters}','${tindo}')"
                        db.execSQL(qry)
                    }
                }
            }
        }
    }

    override fun onUpgrade(
        db: SQLiteDatabase?,
        oldVersion: Int,
        newVersion: Int
    ) {
        val tables = arrayListOf<String>("word", "ayah", "quranRoots")
        if (db != null) {
            for (table in tables) {
                db.execSQL("drop table if exists ${table}")
            }
            onCreate(db)
        }
    }

    companion object {
        fun getSuratInfos(context: Context): SuratInfos {
            val data = mutableListOf<SuratInfo>()
            val suratInfos = SuratInfos("kokom", data)
            val db = DatabaseHelper(context).readableDatabase
            val strcol =
                arrayOf("id", "suratname", "surattext", "suratterjemahan", "countayat", "juz")
            db.query("suratinfo", strcol, null, null, null, null, null).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getInt(0)
                    val suratName = cursor.getString(1)
                    val suratText = cursor.getString(2)
                    val suratTerjemahan = cursor.getString(3)
                    val countAyat = cursor.getInt(4)
                    val juz = cursor.getString(5)
                    data.add(SuratInfo(id, suratName, suratText, suratTerjemahan, countAyat, juz))
                }
            }
            db.close()
            return suratInfos
        }

        fun getRootWord(context: Context, qry: String): RootWord {
            val data = mutableListOf<RootWord>()
            var db = DatabaseHelper(context).readableDatabase
            var rw: RootWord = RootWord()

            db.rawQuery("select * from quranRoots where rootletters = '$qry'", null).use { cursor ->
                while (cursor.moveToNext()) {
                    // Process data
                    val id = cursor.getInt(0)
                    val rootLetters = cursor.getString(1)
                    val generalMeaningen = cursor.getString(2)
                    val generalMeaningIndo = cursor.getString(3)
                    rw = RootWord(id, rootLetters, generalMeaningen, generalMeaningIndo)
                    data.add(rw)
                    break
                }
            }

            val occs = mutableListOf<Word>()
            db.rawQuery("select * from word where rootlettersid = ${rw.id}", null).use { cursor ->
                while (cursor.moveToNext()) {
                    // Process data
                    val id = cursor.getInt(0)
                    val suraID = cursor.getInt(1)
                    val ayaID = cursor.getInt(2)
                    val wordPosition = cursor.getInt(3)
                    val rootLettersId = cursor.getInt(4)
                    val wordAr = cursor.getString(5)
                    val translateIndo = cursor.getString(6)
                    val rootLetters = cursor.getString(7)
                    val word = Word(id,suraID,ayaID,wordPosition,rootLettersId,wordAr,rootLetters,translateIndo)
                    occs.add(word)
                }
            }
            rw.occurences = occs
            db.close()
            return rw
        }

        fun getOccurences(context: Context, i: Int): List<Word> {
            val occs = mutableListOf<Word>()
            var db = DatabaseHelper(context).readableDatabase
            val cols = arrayListOf<String>("id","surahid","ayahid","position","rootlettersid","wordar","rootletters","translateindo")
            db.rawQuery("select * from word where rootlettersid = $i", null).use { cursor ->
                while (cursor.moveToNext()) {
                    // Process data
                    val id = cursor.getInt(0)
                    val suraID = cursor.getInt(1)
                    val ayaID = cursor.getInt(2)
                    val wordPosition = cursor.getInt(3)
                    val rootLettersId = cursor.getInt(4)
                    val wordAr = cursor.getString(5)
                    val translateIndo = cursor.getString(6)
                    val rootLetters = cursor.getString(7)
                    val word = Word(id,suraID,ayaID,wordPosition,rootLettersId,wordAr,rootLetters,translateIndo)
                    occs.add(word)
                }
                return occs
            }
        }
    }
}