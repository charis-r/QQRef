package com.michrohm.qqtab.asmaulhusna

import android.content.Context
import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import com.michrohm.qqtab.CrashHandler
import com.michrohm.qqtab.R
import com.michrohm.qqtab.databinding.ActivityAsmaBinding
import com.michrohm.qqtab.databinding.ActivityMenuBinding
import com.michrohm.qqtab.quran.QuranActivity

class AsmaActivity : AppCompatActivity() {
    val context: Context = this
    private lateinit var binding: ActivityAsmaBinding


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AsmaulHusna.loadAsmas(context.assets)

        binding = ActivityAsmaBinding.inflate(layoutInflater)
        if(AsmaulHusna.asmas != null) {
            val listAdapter = AsmaListAdapter(this, AsmaulHusna.asmas)
            binding.asmaListView.setAdapter(listAdapter)
        }

        Thread.setDefaultUncaughtExceptionHandler(CrashHandler(context))
        setContentView(binding.root)
    }
}