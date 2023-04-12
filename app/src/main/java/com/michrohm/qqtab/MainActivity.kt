package com.michrohm.qqtab

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.viewpager.widget.ViewPager
import com.google.android.material.tabs.TabLayout
import com.michrohm.qqtab.databinding.ActivityMainBinding
import com.michrohm.qqtab.ui.main.BookmarkFragment
import com.michrohm.qqtab.ui.main.SectionsPagerAdapter
import com.michrohm.qqtab.ui.main.SuratFragment

class MainActivity : AppCompatActivity(), AdapterView.OnItemClickListener {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val context: Context = this
        binding = ActivityMainBinding.inflate(layoutInflater)

        Thread.setDefaultUncaughtExceptionHandler(CrashHandler(context))

        setContentView(binding.root)

        val sectionsPagerAdapter = SectionsPagerAdapter(this, supportFragmentManager)
        val viewPager: ViewPager = binding.viewPager
        viewPager.adapter = sectionsPagerAdapter
        val tabs: TabLayout = binding.tabs
        tabs.setupWithViewPager(viewPager)
    }

    private fun jumpToBookmark() {
        try {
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
    }


    override fun onItemClick(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
        val item = parent?.adapter?.getItem(position)
        fun jumpToSurat(noSurat: Int, noAyat: Int) {
            try {
                val ad = binding.viewPager.adapter as SectionsPagerAdapter
                ad.selected = position
                binding.viewPager.currentItem = 1

                //get the fragment
                val tag = "android:switcher:" + R.id.view_pager + ":" + 1
                val f2 = supportFragmentManager.findFragmentByTag(tag) as SuratFragment

                //update view
                f2.gotoSurat(noSurat, noAyat)
            } catch (e: Exception) {
                Toast.makeText(
                    this,
                    e.message,
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        if (item is SuratInfo) {
            jumpToSurat(position + 1, 1)
        } else if (item is Ayat) {
            jumpToSurat(item.suraID, item.ayaNumber + 1)
        } else if (item is Bookmark) {
            jumpToSurat(item.ayat.suraID, item.ayat.ayaNumber + 1)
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
            val bookmark = Bookmark(descText.text.toString(),ayat)
            val cn = Quran.bookmarksList!!.data!!.count()
            if (Quran.addBookmark(this,bookmark)) {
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
            val bookmark = Bookmark(descText.text.toString(),bm.ayat)
            val cn = Quran.bookmarksList!!.data!!.count()
            if (Quran.editBookmark(this,bookmark)) {
                Toast.makeText(this, "Bookmark ditambahkan ", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "Bookmark sudah ada", Toast.LENGTH_LONG).show()
            }
            jumpToBookmark()
        }
        builder.show()
    }

    private fun copyAyatToClipboard(ayat: Ayat) {
        val txt = "${ayat.ayaText}\r\n" +
                "${ayat.translationAyaText}\r\n" +
                "(${Quran.getNamaSurat(ayat.suraID)} ${ayat.suraID}:${ayat.ayaNumber})"
        val clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clipData = ClipData.newPlainText("text", txt)
        clipboardManager.setPrimaryClip(clipData)
        Toast.makeText(this, "text copied to clipboard", Toast.LENGTH_LONG).show()
    }

    fun processItemSelected(listView: ListView, item: MenuItem): Boolean {
        val menuinfo = item.menuInfo as AdapterView.AdapterContextMenuInfo
        val selectpos = menuinfo.position //position in the adapter
        try {
            val ayat = listView.getItemAtPosition(selectpos) as Ayat
            val ayatStr = "${ayat.suraID}:${ayat.ayaNumber}"

            if (item.itemId == R.id.miCopy) {
                copyAyatToClipboard(ayat)
                return true
            } else if (item.itemId == R.id.miBookmark) {
                showBookmarkDlg(ayat)
                return true
            }
        } catch (ex: Exception) {
            //Toast.makeText(this, ex.message, Toast.LENGTH_LONG).show()
        }
        return false
    }

}