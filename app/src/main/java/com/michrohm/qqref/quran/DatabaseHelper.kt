package com.michrohm.qqref.quran

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File
import java.io.FileOutputStream
import java.io.IOException


const val DB_NAME = "quran.db"
const val DB_VERSION = 1

class DatabaseHelper : SQLiteOpenHelper {
    val context: Context


    constructor(context: Context) : super(context, DB_NAME, null, DB_VERSION) {
        this.context = context
    }

    override fun onCreate(db: SQLiteDatabase?) {

    }

    override fun onUpgrade(
        db: SQLiteDatabase?,
        oldVersion: Int,
        newVersion: Int
    ) {

    }

    private fun copyDatabaseFromAssets(context: Context) {
        val dbPath = context.getDatabasePath(DB_NAME).absolutePath

        try {
            val inputStream = context.assets.open(DB_NAME)
            val outputStream = FileOutputStream(dbPath)
            val buffer = ByteArray(1024)
            var length: Int
            while (inputStream.read(buffer).also { length = it } > 0) {
                outputStream.write(buffer, 0, length)
            }
            outputStream.flush()
            outputStream.close()
            inputStream.close()
        } catch (e: IOException) {
            e.printStackTrace()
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
                    val rootLetters = cursor.getString(6)
                    val translateIndo = cursor.getString(7)
                    val verseNumber = cursor.getInt(8)

                    val word = Word(
                        id,
                        suraID,
                        ayaID,
                        wordPosition,
                        rootLettersId,
                        wordAr,
                        rootLetters,
                        translateIndo,
                        verseNumber,
                    )
                    occs.add(word)
                }
            }
            rw.occurences = occs
            db.close()
            return rw
        }


        fun loadAyat(context: Context, i: Int, isbw: Boolean): Ayats {
            val data = mutableListOf<Ayat>()
            val ayats: Ayats = Ayats(data)

            var db = DatabaseHelper(context).readableDatabase
            if (isbw) {
                db.rawQuery("select * from ayah where surahid = $i", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        val ayaID = cursor.getInt(0)
                        val suraID = cursor.getInt(1)
                        val ayaNumber = cursor.getInt(2)
                        val ayaText = cursor.getString(3)
                        val traslateIndo = cursor.getString(4)
                        val juzID = cursor.getInt(5)

                        val ayat = Ayat(
                            ayaID = ayaID,
                            ayaNumber = ayaNumber,
                            ayaText = "",
                            suraID = suraID,
                            translationAyaText = traslateIndo,
                            juzID = juzID,
                            pageNumber = 0,
                            words = arrayListOf()
                        )
                        data.add(ayat)

                        db.rawQuery("select * from word where ayahid = $ayaID", null)
                            .use { cursor2 ->
                                while (cursor2.moveToNext()) {
                                    val id = cursor2.getInt(0)
                                    val suraID = cursor2.getInt(1)
                                    val ayaID = cursor2.getInt(2)
                                    val position = cursor2.getInt(3)
                                    val rootLettersId = cursor2.getInt(4)
                                    val wordAr = cursor2.getString(5)
                                    val translateIndo = cursor2.getString(6)
                                    val rootletters = cursor2.getString(7)
                                    val verseNumber = cursor2.getInt(8)

                                    val word = Word(
                                        id,
                                        suraID,
                                        ayaID,
                                        position,
                                        rootLettersId,
                                        wordAr,
                                        rootletters,
                                        translateIndo,
                                        verseNumber,
                                    )
                                    ayat.words?.add(word)
                                }
                            }
                    }
                }
            } else {
                db.rawQuery("select * from ayah where surahid = $i", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        val ayaID = cursor.getInt(0)
                        val suraID = cursor.getInt(1)
                        val ayaNumber = cursor.getInt(2)
                        val ayaText = cursor.getString(3)
                        val translateIndo = cursor.getString(4)
                        val juzID = cursor.getInt(4)
                        data.add(Ayat(ayaID, ayaNumber, ayaText, suraID, juzID, 0, translateIndo))
                    }
                }
            }
            return ayats
        }
    }
}