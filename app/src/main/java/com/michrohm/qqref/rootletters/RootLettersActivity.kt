package com.michrohm.qqref.rootletters

import android.content.Intent
import android.os.Bundle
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

        try {
            Quran.loadRootWords(assets)
            Quran.loadWords(assets)
        } catch (ex: Exception) {
            Toast.makeText(this, "Error: " + ex.message, Toast.LENGTH_LONG).show()
        }

        if (intent != null && intent.hasExtra("qry")) {
            qry = intent.getStringExtra("qry")
        } else if (qry.isNullOrEmpty()) {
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
            run {
                val intent = Intent(this, QuranActivity::class.java)
                val word = parent.adapter.getItem(position) as Word

                val qryval = "${word.suraID}:${word.verseNumber}:${word.id}"
                intent.putExtra("qry", qryval)

                startActivity(intent)
            }
        }
    }

    fun loadRootAyahsList(qry: String) {
        CoroutineScope(Dispatchers.Main).launch {
            // Show loading indicator if needed

            val rw = withContext(Dispatchers.IO) { // Perform loading on a background thread
                Quran.getRootWord(qry)
            }

            // Update UI with loaded data
            txtRootLettersHeader.text = qry
            if (rw != null) {
                wvRootLettersGeneralMeaning.loadData(rw.generalMeaningId!!, "text/html", "UTF-8")
                if (rw.occurences != null && rw.occurences!!.isNotEmpty()) {
                    txtRootLettersCount.text = getString(R.string.found_label, rw.occurences!!.size)
                    val occs = withContext(Dispatchers.IO) {
                        Quran.getWords(this@RootLettersActivity.assets, rw.occurences!!)
                    }
                    val adapter = RootWordListAdapter(this@RootLettersActivity, occs)
                    lvRootLettersAyahs.adapter = adapter
                }
            } else {
                lvRootLettersAyahs.adapter = null
                txtRootLettersCount.text = getString(R.string.found_label, 0)
            }

            // Hide loading indicator if needed
        }
    }

}