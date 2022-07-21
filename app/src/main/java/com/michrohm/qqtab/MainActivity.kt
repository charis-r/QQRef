package com.michrohm.qqtab

import android.os.Bundle
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import androidx.viewpager.widget.ViewPager
import androidx.appcompat.app.AppCompatActivity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.AdapterView
import android.widget.Toast
import com.michrohm.qqtab.ui.main.SectionsPagerAdapter
import com.michrohm.qqtab.databinding.ActivityMainBinding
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

    override fun onItemClick(p0: AdapterView<*>?, p1: View?, position: Int, p3: Long) {
        Toast.makeText(
            this,
            "Position $position clicked",
            Toast.LENGTH_LONG
        ).show()
        try {
            val ad = binding.viewPager.adapter as SectionsPagerAdapter
            ad.selected = position
            binding.viewPager.currentItem = 1

            var tag = "android:switcher:" + R.id.view_pager + ":" + 1
            val f2 = supportFragmentManager.findFragmentByTag(tag) as SuratFragment
            f2.gotoSurat(position)
        }catch (e: Exception){
            Toast.makeText(
                this,
                e.message,
                Toast.LENGTH_LONG
            ).show()
        }
    }


}