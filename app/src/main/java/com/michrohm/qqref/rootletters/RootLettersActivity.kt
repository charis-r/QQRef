package com.michrohm.qqref.rootletters

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.webkit.WebView
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.*
import com.michrohm.qqref.R
import com.michrohm.qqref.custom.onDrawableEndClick
import com.michrohm.qqref.quran.DictHtml
import com.michrohm.qqref.quran.LatinRoots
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
    lateinit var llRootCandidates: LinearLayout
    lateinit var tvRootCandidatesLabel: TextView
    lateinit var lvRootCandidates: ListView
    var qry: String? = null

    // Back goes from a root picked out of the Latin candidate list back to that list.
    // Enabled only while such a root is shown; otherwise Back leaves the screen as usual.
    private val backToCandidates = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = showCandidateList(true)
    }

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
        llRootCandidates = findViewById(R.id.llRootCandidates)
        tvRootCandidatesLabel = findViewById(R.id.tvRootCandidatesLabel)
        lvRootCandidates = findViewById(R.id.lvRootCandidates)
        onBackPressedDispatcher.addCallback(this, backToCandidates)
        lvRootCandidates.setOnItemClickListener { parent, _, position, _ ->
            val cand = parent.adapter.getItem(position) as LatinRoots.Candidate
            showRoot(cand.root)
            backToCandidates.isEnabled = true
        }
        DictHtml.handleWordLinks(wvRootLettersGeneralMeaning, this)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(
                wvRootLettersGeneralMeaning.getSettings(),
                true
            )
        }

        try {
            Quran.loadRootWords()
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
        val text = qry.trim()
        if (LatinRoots.isLatin(text)) loadLatinCandidates(text) else showRoot(text)
    }

    /** Latin word (Indonesian spelling, e.g. "ramadhan"): list candidate roots to tap. */
    private fun loadLatinCandidates(text: String) {
        CoroutineScope(Dispatchers.Main).launch {
            val cands = withContext(Dispatchers.IO) { Quran.latinRootCandidates(text) }
            tvRootCandidatesLabel.text =
                if (cands.isEmpty()) getString(R.string.latin_no_match, text)
                else getString(R.string.latin_candidates_label, text)
            lvRootCandidates.adapter = RootCandidateListAdapter(this@RootLettersActivity, cands)
            showCandidateList(true)
        }
    }

    /** Candidate list in place of the root detail and occurrence list, or back. */
    private fun showCandidateList(show: Boolean) {
        val rootViews = if (show) View.GONE else View.VISIBLE
        llRootCandidates.visibility = if (show) View.VISIBLE else View.GONE
        wvRootLettersGeneralMeaning.visibility = rootViews
        txtRootLettersCount.visibility = rootViews
        lvRootLettersAyahs.visibility = rootViews
        // INVISIBLE, not GONE: the header stays in the layout so nothing shifts.
        txtRootLettersHeader.visibility = if (show) View.INVISIBLE else View.VISIBLE
        backToCandidates.isEnabled = false
    }

    /** Root (Arabic, any spelling) or dictionary headword: show its detail and occurrences. */
    private fun showRoot(text: String) {
        showCandidateList(false)
        CoroutineScope(Dispatchers.Main).launch {
            // Show loading indicator if needed

            // All queries run on a background thread; the database must not be read on the UI thread.
            // resolveRoot accepts "رحم", "رَحِمَ", "ر ح م" or a dictionary headword like "أَبَى".
            val root = withContext(Dispatchers.IO) { Quran.resolveRoot(text) }
            if (root == null) {
                txtRootLettersHeader.text = text
                wvRootLettersGeneralMeaning.loadDataWithBaseURL(
                    DictHtml.BASE_URL, DictHtml.notFoundPage(text), "text/html", "UTF-8", null
                )
                txtRootLettersCount.text = getString(R.string.found_label, 0)
                lvRootLettersAyahs.adapter = null
                return@launch
            }
            val (html, occs) = withContext(Dispatchers.IO) {
                Quran.getRootDictHtml(root) to Quran.getRootOccurrences(root)
            }

            // Update UI with loaded data. Detail text comes from table `dict` (KamusAlQuran.txt).
            txtRootLettersHeader.text = root
            wvRootLettersGeneralMeaning.loadDataWithBaseURL(DictHtml.BASE_URL, html, "text/html", "UTF-8", null)
            txtRootLettersCount.text = getString(R.string.found_label, occs.size)
            lvRootLettersAyahs.adapter =
                if (occs.isNotEmpty()) RootWordListAdapter(this@RootLettersActivity, occs) else null

            // Hide loading indicator if needed
        }
    }

}
