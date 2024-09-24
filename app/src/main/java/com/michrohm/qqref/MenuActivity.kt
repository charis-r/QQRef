package com.michrohm.qqref

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.michrohm.qqref.asmaulhusna.AsmaActivity
import com.michrohm.qqref.quran.QuranActivity
import com.michrohm.qqref.databinding.ActivityMenuBinding

class MenuActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMenuBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_menu)
        binding = ActivityMenuBinding.inflate(layoutInflater)
        binding.btnQqref.setOnClickListener {
            val intent = Intent(this, QuranActivity::class.java)
            intent.putExtra("key", "")
            startActivity(intent)
        }

        binding.btnAsma.setOnClickListener {
            val intent = Intent(this, AsmaActivity::class.java)
            intent.putExtra("key", "")
            startActivity(intent)
        }
        Thread.setDefaultUncaughtExceptionHandler(CrashHandler())
        setContentView(binding.root)
    }

}

