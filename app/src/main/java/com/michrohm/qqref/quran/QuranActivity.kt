package com.michrohm.qqref.quran

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.AdapterView
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.viewpager.widget.ViewPager
import com.google.android.material.tabs.TabLayout
import com.michrohm.qqref.CrashHandler
import com.michrohm.qqref.R
import com.michrohm.qqref.databinding.ActivityQuranBinding
import com.michrohm.qqref.quran.ui.BookmarkFragment
import com.michrohm.qqref.quran.ui.SectionsPagerAdapter
import com.michrohm.qqref.quran.ui.SuratFragment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class QuranActivity : AppCompatActivity(), AdapterView.OnItemClickListener {

    private lateinit var binding: ActivityQuranBinding
    lateinit var dbHelper: DatabaseHelper
    lateinit var database: android.database.sqlite.SQLiteDatabase

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityQuranBinding.inflate(layoutInflater)
        val context:Context = this
        Thread.setDefaultUncaughtExceptionHandler(CrashHandler())
        setContentView(binding.root)
        binding.imageView5.setOnClickListener {
            try {
                this.showAboutDlg()
            } catch (ex: Exception) {
                Toast.makeText(
                    this,
                    ex.message,
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        val sectionsPagerAdapter = SectionsPagerAdapter(this, supportFragmentManager)
        val viewPager: ViewPager = binding.viewPager
        viewPager.adapter = sectionsPagerAdapter
        val tabs: TabLayout = binding.tabs

        CoroutineScope(Dispatchers.Main).launch {
            //Quran.loadRootWords(context)
        }

        fun populateDB() {
            try {
                dbHelper = DatabaseHelper(this);
                val job = CoroutineScope(Dispatchers.Main).launch {
                    val startTime = System.currentTimeMillis()
                    val database =
                        withContext(Dispatchers.IO) { // Perform loading on a background thread
                            dbHelper.getWritableDatabase();
                            val endTime = System.currentTimeMillis()
                            println("Duration: ${endTime - startTime} ms")
                        }
                    //update ui
                    tabs.setupWithViewPager(viewPager)
                    val qry: String?
                    if (intent != null && intent.hasExtra("qry")) {
                        qry = intent.getStringExtra("qry")
                        if (!qry.isNullOrBlank()) {
                            val ad = binding.viewPager.adapter as SectionsPagerAdapter
                            val sp = qry.split(":")
                            if (sp.size >= 2) {
                                ad.noSurat = sp[0].toInt()
                                ad.noAyat = sp[1].toInt()
                                ad.noKata = sp[2].toInt()
                                ad.isByWord = true
                                ad.selected = 1
                                binding.viewPager.currentItem = 1
                            }
                        }
                    }
                }
            } catch (ex: Exception) {
                println(ex.message)
                Toast.makeText(this, ex.message, Toast.LENGTH_LONG).show()
            }
        }
        populateDB()
    }

    private fun jumpToBookmark() = try {
        val ad = binding.viewPager.adapter as SectionsPagerAdapter
        ad.selected = 4
        binding.viewPager.currentItem = 3

        //get the fragment
        val tag = "android:switcher:" + R.id.view_pager + ":" + 3
        val f2 = supportFragmentManager.findFragmentByTag(tag) as BookmarkFragment

        //update view
        f2.displayBookmarks(this)
    } catch (e: Exception) {
        Toast.makeText(
            this,
            e.message,
            Toast.LENGTH_LONG
        ).show()
    }


    fun jumpToSurat(noSurat: Int, noAyat: Int) = try {
        val ad = binding.viewPager.adapter as SectionsPagerAdapter
        ad.selected = 1
        binding.viewPager.currentItem = 1

        //get the fragment
        val tag = "android:switcher:${R.id.view_pager}:1"
        var f2 = supportFragmentManager.findFragmentByTag(tag)
        if (f2 != null) {
            f2 = f2 as SuratFragment
            //update view
            f2.gotoSurat(noSurat, noAyat)
        } else {

        }
    } catch (e: Exception) {
        Toast.makeText(
            this,
            "kokom " + e.message,
            Toast.LENGTH_LONG
        ).show()
    }

    override fun onItemClick(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
        when (val item = parent?.adapter?.getItem(position)) {
            is SuratInfo -> {
                jumpToSurat(position + 1, 1)
            }

            is Ayat -> {
                jumpToSurat(item.suraID, item.ayaNumber)
            }

            is Bookmark -> {
                jumpToSurat(item.ayat.suraID, item.ayat.ayaNumber)
            }
        }
    }

    @SuppressLint("SetTextI18n")
    private fun showBookmarkDlg(ayat: Ayat) {
        val builder = AlertDialog.Builder(this)
        val inflater = layoutInflater
        val dialogLayout = inflater.inflate(R.layout.dialog_bookmark, null)
        val ayatText = dialogLayout.findViewById<TextView>(R.id.tvAyatBookmark)
        val descText = dialogLayout.findViewById<TextView>(R.id.etBookmarkDesc)
        ayatText.text = "${ayat.suraID}:${ayat.ayaNumber}"

        builder.setView(dialogLayout)
        builder.setPositiveButton("OK") { _, _ ->
            val bookmark = Bookmark(descText.text.toString(), ayat)
            if (Quran.addBookmark(this, bookmark)) {
                Toast.makeText(this, "Bookmark ditambahkan ", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "Bookmark sudah ada", Toast.LENGTH_LONG).show()
            }
            jumpToBookmark()
        }
        builder.show()
    }

    @SuppressLint("SetTextI18n")
    fun showEditBookmarkDlg(bm: Bookmark) {
        val builder = AlertDialog.Builder(this)
        val inflater = layoutInflater
        val dialogLayout = inflater.inflate(R.layout.dialog_bookmark, null)
        val ayatText = dialogLayout.findViewById<TextView>(R.id.tvAyatBookmark)
        val descText = dialogLayout.findViewById<TextView>(R.id.etBookmarkDesc)
        ayatText.text = "${bm.ayat.suraID}:${bm.ayat.ayaNumber}"
        descText.text = bm.description

        builder.setView(dialogLayout)
        builder.setPositiveButton("OK") { _, _ ->
            val bookmark = Bookmark(descText.text.toString(), bm.ayat)
            if (Quran.editBookmark(this, bookmark)) {
                Toast.makeText(this, "Bookmark updated ", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "Bookmark sudah ada", Toast.LENGTH_LONG).show()
            }
            jumpToBookmark()
        }
        builder.show()
    }

    private fun showAboutDlg() {
        val builder = AlertDialog.Builder(this)
        val inflater = layoutInflater
        val dialogLayout = inflater.inflate(R.layout.dialog_about, null)
        val versionText = dialogLayout.findViewById<TextView>(R.id.versionText)
        versionText.text = getString(R.string.versionText)

        val packageManager = this.packageManager
        val packageName = this.packageName
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            packageManager.getPackageInfo(packageName, 0)
        }
        versionText.text = getString(R.string.versionWithNumber, packageInfo.versionName)

        builder.setView(dialogLayout)
        builder.show()
    }

    private fun copyAyatToClipboard(ayat: Ayat) {
        var arnum = ""
        if (ayat.ayaNumber > 0)
            arnum = "(${Quran.lattoarnum(ayat.ayaNumber)})"

        val txt = "${ayat.ayaText}${arnum}\r\n" +
                "${ayat.translationAyaText}\r\n" +
                "(${Quran.getNamaSurat(ayat.suraID)} ${ayat.suraID}:${ayat.ayaNumber})"
        val clipboardManager = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        val clipData = ClipData.newPlainText("text", txt)
        clipboardManager.setPrimaryClip(clipData)
        Toast.makeText(this, "text copied to clipboard", Toast.LENGTH_LONG).show()
    }

    fun processItemSelected(listView: ListView, item: MenuItem): Boolean {
        val menuinfo = item.menuInfo as AdapterView.AdapterContextMenuInfo
        val selectpos = menuinfo.position //position in the adapter
        try {
            val ayat = listView.getItemAtPosition(selectpos) as Ayat

            if (item.itemId == R.id.miCopy) {
                copyAyatToClipboard(ayat)
                return true
            } else if (item.itemId == R.id.miBookmark) {
                showBookmarkDlg(ayat)
                return true
            }
        } catch (ex: Exception) {
            //Toast.makeText(this, ex.message, Toast.LENGTH_LONG).show()
            println(ex.message)
        }
        return false
    }

}

