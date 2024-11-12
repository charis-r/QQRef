package com.michrohm.qqref.rootletters

import android.content.Intent
import android.os.Bundle
import android.text.method.ScrollingMovementMethod
import android.view.KeyEvent
import android.view.View
import android.webkit.WebView
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.michrohm.qqref.R
import com.michrohm.qqref.custom.onDrawableEndClick
import com.michrohm.qqref.quran.Quran
import com.michrohm.qqref.quran.QuranActivity

class RootLettersActivity : AppCompatActivity() {
    lateinit var btnRootLettersQ:Button
    lateinit var etRootLetersQ:EditText
    lateinit var txtRootLettersHeader:TextView
    lateinit var wvRootLettersGeneralMeaning:WebView
    lateinit var lvRootLettersAyahs:ListView
    lateinit var txtRootLettersCount:TextView
    var qry:String? = null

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
        if(WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(wvRootLettersGeneralMeaning.getSettings(), true);
        }

        try {
            Quran.loadRootWords(assets)
            Quran.loadWords(assets)
        } catch (ex: Exception) {
            Toast.makeText(this, "Error: " + ex.message, Toast.LENGTH_LONG).show()
        }

       if(intent != null && intent.hasExtra("qry")){
            qry = intent.getStringExtra("qry")
        } else if(qry.isNullOrEmpty()){
            qry = "ا د م"
        }
        etRootLetersQ.setText(qry)
        loadRootAyahsList(qry!!)

        btnRootLettersQ.setOnClickListener {
            loadRootAyahsList(etRootLetersQ.text.toString())
        }

        etRootLetersQ.setOnKeyListener(View.OnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_UP) {
                loadRootAyahsList(etRootLetersQ.text.toString())
                return@OnKeyListener false
            }
            false
        })

        etRootLetersQ.onDrawableEndClick {
            etRootLetersQ.setText("")
        }

        lvRootLettersAyahs.setOnItemClickListener { parent, _, position, _ ->
            run{
                val intent = Intent(this, QuranActivity::class.java)
                val a = parent.adapter.getItem(position) as String
                val sp = a.split(":")
                val word = Quran.words.find {x -> x.suraID == sp[0].toInt() &&
                        x.verseNumber == sp[1].toInt()
                        && x.wordPosition == sp[2].toInt() }
                if(word != null) {
                    val _id = word.id
                    val qry_val = "${sp[0]}:${sp[1]}:${_id}"
                    intent.putExtra("qry", qry_val)
                }
                startActivity(intent)
            }
        }
    }

    fun loadRootAyahsList(qry: String) {
        txtRootLettersHeader.text = etRootLetersQ.text
        val rw = Quran.getRootWord(qry)
        txtRootLettersHeader.text = qry
        if (rw != null) {
            wvRootLettersGeneralMeaning.loadData(rw.general_meaning_id!!, "text/html", "UTF-8")
            if(rw.occurences != null && rw.occurences!!.size > 0) {
                txtRootLettersCount.text = "Ditemukan: " + rw.occurences!!.size.toString()
                val adapter = RootWordListAdapter(this, rw.occurences!!)
                lvRootLettersAyahs.adapter = adapter
            }
        } else {
            lvRootLettersAyahs.adapter = null
            txtRootLettersCount.text = "Ditemukan: 0"
        }
    }
}