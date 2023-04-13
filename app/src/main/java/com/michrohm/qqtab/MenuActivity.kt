package com.michrohm.qqtab

import android.content.Context
import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.util.AttributeSet
import android.view.View
import com.michrohm.qqtab.databinding.ActivityMainBinding
import com.michrohm.qqtab.databinding.ActivityMenuBinding

class MenuActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMenuBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_menu)
        val context: Context = this
        binding = ActivityMenuBinding.inflate(layoutInflater)
        binding.btnQqref.setOnClickListener {
            val intent = Intent(this, MainActivity::class.java)
            intent.putExtra("key", "")
            startActivity(intent)
        }
        Thread.setDefaultUncaughtExceptionHandler(CrashHandler(context))
        setContentView(binding.root)
    }

}