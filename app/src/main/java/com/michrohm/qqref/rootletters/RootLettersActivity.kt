package com.michrohm.qqref.rootletters

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.webkit.WebView
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.*
import com.michrohm.qqref.R
import com.michrohm.qqref.custom.onDrawableEndClick
import com.michrohm.qqref.quran.Quran
import com.michrohm.qqref.quran.QuranActivity
import com.michrohm.qqref.quran.Word

class RootLettersActivity : AppCompatActivity() {
    lateinit var btnRootLettersQ: Button
    lateinit var etRootLetersQ: EditText
    lateinit var txtRootLettersHeader: TextView
    lateinit var wvRootLettersGeneralMeaning: WebView
    lateinit var lvRootLettersAyahs: ListView
    lateinit var txtRootLettersCount: TextView
    var qry: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_root_letters)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        //val context = context as RootLettersActivity
        btnRootLettersQ = findViewById<Button>(R.id.btnRootLettersQ)
        etRootLetersQ = findViewById<EditText>(R.id.etRootLetersQ)
        txtRootLettersHeader = findViewById<TextView>(R.id.txtRootLettersHeader)
        lvRootLettersAyahs = findViewById<ListView>(R.id.lvRootLettersAyahs)
        txtRootLettersCount = findViewById<TextView>(R.id.txtRootLettersCount)
        wvRootLettersGeneralMeaning = findViewById<WebView>(R.id.wvRootLettersGeneralMeaning)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(
                wvRootLettersGeneralMeaning.getSettings(),
                true
            )
        }

        if (intent != null && intent.hasExtra("qry")) {
            qry = intent.getStringExtra("qry")
        } else if (qry.isNullOrEmpty()) {
            qry = "ا د م"
        }

        etRootLetersQ.setText(qry)
        val context: Context = this

        CoroutineScope(Dispatchers.Main).launch {
            //Quran.loadRootWords(context)
            loadRootAyahsList(context,qry!!)
        }

        btnRootLettersQ.setOnClickListener {
            loadRootAyahsList(context, etRootLetersQ.text.toString())
        }

        etRootLetersQ.setOnKeyListener(View.OnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_UP) {
                loadRootAyahsList(context, etRootLetersQ.text.toString())
                return@OnKeyListener false
            }
            false
        })

        etRootLetersQ.onDrawableEndClick {
            etRootLetersQ.setText("")
        }

        lvRootLettersAyahs.setOnItemClickListener { parent, _, position, _ ->
            run {
                val intent = Intent(this, QuranActivity::class.java)
                val word = parent.adapter.getItem(position) as Word

                val qryval = "${word.surahid}:${word.ayahnumber}:${word.id}"
                intent.putExtra("qry", qryval)

                startActivity(intent)
            }
        }
    }

    fun loadRootAyahsList(context:Context,qry: String) {
        val rw = Quran.getRootWord(context, qry)
        txtRootLettersHeader.text = qry

        if (rw!=null && rw.id != 0) {
            val html = """<html><head></head><body style="text-align:justify;font-family:sans-serif;
                |font-size:0.9em;">${rw.generalmeaningid}</body></html>""".trimMargin()
            wvRootLettersGeneralMeaning.loadData(html, "text/html", "UTF-8")
            if (rw.occurences != null && rw.occurences!!.isNotEmpty()) {

                txtRootLettersCount.text = getString(R.string.found_label, rw.occurences!!.size)
                val adapter = RootWordListAdapter(this@RootLettersActivity, rw.occurences!!)
                lvRootLettersAyahs.adapter = adapter
            }
        } else {
            lvRootLettersAyahs.adapter = null
            txtRootLettersCount.text = getString(R.string.found_label, 0)
            wvRootLettersGeneralMeaning.loadData("", "text/html", "UTF-8")
        }
    }
}