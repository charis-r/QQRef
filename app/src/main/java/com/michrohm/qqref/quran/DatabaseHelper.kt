package com.michrohm.qqref.quran

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow


const val DB_NAME = "quran.db"
const val DB_VERSION = 1

class DatabaseHelper : SQLiteOpenHelper {
    var context: Context

    constructor(ctx: Context) : super(ctx, DB_NAME, null, DB_VERSION) {
        context = ctx
    }

    override fun onCreate(db: SQLiteDatabase?) {

    }

    override fun onUpgrade(
        db: SQLiteDatabase?,
        oldVersion: Int,
        newVersion: Int
    ) {

    }


    fun getSuratInfos(): SuratInfos {
        val data = mutableListOf<SuratInfo>()
        val suratInfos = SuratInfos("kokom", data)
        var db = this.readableDatabase
        Log.d("fun getSuratInfos", ">>>>>>>Loading SuratInfos")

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

    fun getRootWord(qry: String): RootWord? {
        var rw: RootWord? = null
        var db = this.readableDatabase
        Log.d("fun getRootWord", ">>>>>>>Loading RootWords")

        db.rawQuery("select * from quranRoots where rootletters = '$qry'", null)
            .use { cursor ->
                if (cursor.moveToNext()) {
                    // Process data
                    val id = cursor.getInt(0)
                    val rootLetters = cursor.getString(1)
                    val generalMeaningen = cursor.getString(2)
                    val generalMeaningIndo = cursor.getString(3)
                    rw = RootWord(id, rootLetters, generalMeaningen, generalMeaningIndo)

                    val occs = mutableListOf<Word>()
                    db.rawQuery("select * from word where rootlettersid = ${rw.id}", null)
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
                                    id = id,
                                    surahid = suraID,
                                    ayahid = ayaID,
                                    position = position,
                                    rootlettersid = rootLettersId,
                                    wordar = wordAr,
                                    rootletters = rootletters,
                                    translateindo = translateIndo,
                                    ayahnumber = verseNumber,
                                )
                                occs.add(word)
                            }
                            rw.occurences = occs
                            db.close()
                        }
                }
            }
        return rw
    }

    fun queryAyat(
        nosurat: Int,
        from: Int,
        to: Int,
        isbw: Boolean
    ): List<Ayat> {
        val data = mutableListOf<Ayat>()
        var db = this.readableDatabase
        Log.d("fun queryAyat", ">>>>>>>Loading Ayat")

        var qry =
            "select * from ayah where surahid = $nosurat and ayahnumber between $from and $to"
        if (isbw) {
            db.rawQuery(qry, null).use { cursor ->
                while (cursor.moveToNext()) {
                    val ayaID = cursor.getInt(0)
                    val suraID = cursor.getInt(1)
                    val ayaNumber = cursor.getInt(2)
                    cursor.getString(3)
                    val traslateIndo = cursor.getString(4)
                    val juzID = cursor.getInt(5)

                    val ayat = Ayat(
                        id = ayaID,
                        ayahnumber = ayaNumber,
                        ayahar = "",
                        surahid = suraID,
                        translateindo = traslateIndo,
                        juzid = juzID,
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
                                    id = id,
                                    surahid = suraID,
                                    ayahid = ayaID,
                                    position = position,
                                    rootlettersid = rootLettersId,
                                    wordar = wordAr,
                                    rootletters = rootletters,
                                    translateindo = translateIndo,
                                    ayahnumber = verseNumber,
                                )
                                ayat.words?.add(word)
                            }
                        }
                }
            }
        } else {
            db.rawQuery(qry, null).use { cursor ->
                while (cursor.moveToNext()) {
                    val ayaID = cursor.getInt(0)
                    val suraID = cursor.getInt(1)
                    val ayaNumber = cursor.getInt(2)
                    val ayaText = cursor.getString(3)
                    val translateIndo = cursor.getString(4)
                    val juzID = cursor.getInt(5)
                    data.add(
                        Ayat(
                            id = ayaID,
                            ayahnumber = ayaNumber,
                            ayahar = ayaText,
                            surahid = suraID,
                            translateindo = translateIndo,
                            juzid = juzID,
                        )
                    )
                }
            }
        }
        db.close()
        return data
    }
}


@Dao
interface suratinfoDao {
    @Query("SELECT * FROM suratinfo")
    fun getAll(): List<SuratInfo>

    @Query("SELECT * FROM suratinfo")
    fun getAllAsFlow(): Flow<List<SuratInfo>>

    @Query("SELECT * FROM suratinfo WHERE id IN (:Ids)")
    fun loadAllByIds(Ids: IntArray): List<SuratInfo>

    @Query("SELECT * FROM SuratInfo WHERE suratname LIKE :suratname LIMIT 1")
    fun findBySuratName(suratname: String): SuratInfo

    @Insert
    fun insertAll(vararg users: SuratInfo)

    @Delete
    fun delete(user: SuratInfo)
}

interface DB {
    fun clearAllTables() {}
    fun initialize()
}

@Dao
interface SuratInfoDao {
    @Insert
    suspend fun insert(items: List<SuratInfo>)

    @Query("SELECT * FROM SuratInfo")
    fun getAllAsFlow(): Flow<List<SuratInfo>>

    @Query("SELECT count(*) FROM SuratInfo")
    suspend fun count(): Int

    @Query("SELECT * FROM SuratInfo")
    fun getAll(): Flow<List<SuratInfo>>
}


@Database(entities = [SuratInfo::class], version = 1)
abstract class AppDatabase : RoomDatabase() {
    abstract fun suratInfoDao(): SuratInfoDao
}

fun createDb(context: Context): AppDatabase {
    val db = Room.databaseBuilder(
        context = context,
        AppDatabase::class.java,
        DB_NAME
    ).build()
    return db
}

suspend fun getSuratInfos(db: AppDatabase): SuratInfos {
    val data = mutableListOf<SuratInfo>()
    val kk = db.suratInfoDao().getAll().collect {
        data.addAll(it)
    }
    val suratInfos = SuratInfos("kokom", data)
    return suratInfos
}