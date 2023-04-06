package com.michrohm.qqtab

import android.os.Bundle
import android.view.ContextMenu
import android.view.View
import android.widget.AdapterView
import android.widget.Toast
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

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val sectionsPagerAdapter = SectionsPagerAdapter(this, supportFragmentManager)
        val viewPager: ViewPager = binding.viewPager
        viewPager.adapter = sectionsPagerAdapter
        val tabs: TabLayout = binding.tabs
        tabs.setupWithViewPager(viewPager)
    }

    fun jumpToBookmark() {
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
        /*Toast.makeText(
            this,
            "kokom ${item?.toString()}",
            Toast.LENGTH_LONG
        ).show() */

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
            val ayat = item
            jumpToSurat(ayat.suraID, ayat.ayaNumber + 1)
        }
    }
}