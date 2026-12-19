package com.michrohm.qqref.rootletters

import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.webkit.WebView
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.*
import com.michrohm.qqref.R
import com.michrohm.qqref.custom.onDrawableEndClick
import com.michrohm.qqref.quran.DictEntry
import com.michrohm.qqref.quran.DictHtml
import com.michrohm.qqref.quran.LatinRoots
import com.michrohm.qqref.quran.Quran
import com.michrohm.qqref.quran.QuranActivity
import com.michrohm.qqref.quran.Word

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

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
    lateinit var swReadingMode: Switch

    private var isReadingMode = false
    private var allDictEntries: List<DictEntry> = emptyList()
    private var savedReadingScrollY: Int = 0
    var qry: String? = null

    private fun saveReadingScrollPosition() {
        if (isReadingMode && ::wvRootLettersGeneralMeaning.isInitialized) {
            val y = wvRootLettersGeneralMeaning.scrollY
            if (y > 0) {
                savedReadingScrollY = y
                getSharedPreferences("root_prefs", MODE_PRIVATE).edit()
                    .putInt("READING_SCROLL_Y", y)
                    .apply()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        saveReadingScrollPosition()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        saveReadingScrollPosition()
        outState.putInt("READING_SCROLL_Y", savedReadingScrollY)
    }

    // Back goes from a root picked out of the Latin candidate list back to that list.
    // Enabled only while such a root is shown; otherwise Back leaves the screen as usual.
    private val backToCandidates = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = showCandidateList(true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_root_letters)
        savedReadingScrollY = savedInstanceState?.getInt("READING_SCROLL_Y", 0)
            ?: getSharedPreferences("root_prefs", MODE_PRIVATE).getInt("READING_SCROLL_Y", 0)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        btnRootLettersQ = findViewById<Button>(R.id.btnRootLettersQ)
        etRootLetersQ = findViewById<EditText>(R.id.etRootLetersQ)
        txtRootLettersHeader = findViewById<TextView>(R.id.txtRootLettersHeader)
        lvRootLettersAyahs = findViewById<ListView>(R.id.lvRootLettersAyahs)
        txtRootLettersCount = findViewById<TextView>(R.id.txtRootLettersCount)
        wvRootLettersGeneralMeaning = findViewById<WebView>(R.id.wvRootLettersGeneralMeaning)
        llRootCandidates = findViewById(R.id.llRootCandidates)
        tvRootCandidatesLabel = findViewById(R.id.tvRootCandidatesLabel)
        lvRootCandidates = findViewById(R.id.lvRootCandidates)
        swReadingMode = findViewById(R.id.swReadingMode)

        wvRootLettersGeneralMeaning.settings.javaScriptEnabled = true

        swReadingMode.isChecked = isReadingMode
        swReadingMode.setOnCheckedChangeListener { _, isChecked ->
            isReadingMode = isChecked
            applyMode()
        }
        applyMode()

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
        val displayQry = if (qry?.startsWith("-") == true) "-" else qry
        etRootLetersQ.setText(displayQry)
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

                val qryval = if (word.wordPosition > 0) "${word.suraID}:${word.verseNumber}:${word.wordPosition}" else "${word.suraID}:${word.verseNumber}"
                intent.putExtra("qry", qryval)

                startActivity(intent)
            }
        }
    }

    fun loadRootAyahsList(qry: String) {
        val text = qry.trim()
        if (text.isEmpty()) return

        if (isReadingMode) {
            jumpToHeadword(text)
            return
        }

        if (text.startsWith("-") || !LatinRoots.isLatin(text)) {
            showRoot(text)
        } else {
            loadLatinCandidates(text)
        }
    }

    private fun jumpToHeadword(text: String) {
        val q = text.trim()
        if (q.isEmpty()) return
        val lowerText = q.lowercase()

        if (allDictEntries.isEmpty()) {
            allDictEntries = Quran.getAllDictEntries()
        }

        // 1. Direct match on headword, idTrans, or root string
        var idx = allDictEntries.indexOfFirst {
            it.headword.lowercase().contains(lowerText) ||
            it.idTrans.lowercase().contains(lowerText) ||
            it.root.lowercase().contains(lowerText)
        }

        // 2. Flexible Latin root candidate match (e.g. "ramadhan" -> "ر م ض", "sholat" -> "ص ل و")
        if (idx == -1 && LatinRoots.isLatin(q)) {
            val cands = Quran.latinRootCandidates(q)
            if (cands.isNotEmpty()) {
                val bestRoot = cands.first().root
                idx = allDictEntries.indexOfFirst { it.root == bestRoot }
            }
        }

        // 3. Resolved root match (e.g. Arabic query or spelled root)
        if (idx == -1) {
            val resolved = Quran.resolveRoot(q)
            if (resolved != null) {
                idx = allDictEntries.indexOfFirst { it.root == resolved }
            }
        }

        if (idx != -1) {
            val entry = allDictEntries[idx]
            val particleCat = DictHtml.getParticleCategory(entry.root)
            txtRootLettersHeader.text = particleCat?.headword?.substringBefore(" ") ?: entry.root.ifEmpty { entry.headword }
            wvRootLettersGeneralMeaning.evaluateJavascript(
                "var el = document.getElementById('entry-$idx'); if (el) el.scrollIntoView({behavior:'smooth'});",
                null
            )
        } else {
            showRoot(q)
        }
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
        txtRootLettersCount.visibility = if (isReadingMode) View.GONE else rootViews
        lvRootLettersAyahs.visibility = if (isReadingMode) View.GONE else rootViews
        // INVISIBLE, not GONE: the header stays in the layout so nothing shifts.
        txtRootLettersHeader.visibility = if (show) View.INVISIBLE else View.VISIBLE
        backToCandidates.isEnabled = false
    }

    private fun applyMode() {
        val params = wvRootLettersGeneralMeaning.layoutParams as ConstraintLayout.LayoutParams

        params.topToTop = ConstraintLayout.LayoutParams.UNSET
        params.topToBottom = R.id.etRootLetersQ

        if (isReadingMode) {
            txtRootLettersCount.visibility = View.GONE
            lvRootLettersAyahs.visibility = View.GONE

            params.height = 0
            params.matchConstraintPercentHeight = 1.0f
            params.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
            params.bottomToTop = ConstraintLayout.LayoutParams.UNSET
            wvRootLettersGeneralMeaning.layoutParams = params

            CoroutineScope(Dispatchers.Main).launch {
                val (entries, fullHtml) = withContext(Dispatchers.IO) {
                    Quran.getAllDictEntries() to Quran.getFullDictHtml()
                }
                allDictEntries = entries
                wvRootLettersGeneralMeaning.loadDataWithBaseURL(DictHtml.BASE_URL, fullHtml, "text/html", "UTF-8", null)
                val currentText = etRootLetersQ.text.toString().trim()
                if (currentText.isNotEmpty()) {
                    jumpToHeadword(currentText)
                } else if (savedReadingScrollY > 0) {
                    wvRootLettersGeneralMeaning.postDelayed({
                        if (isReadingMode) {
                            wvRootLettersGeneralMeaning.scrollTo(0, savedReadingScrollY)
                        }
                    }, 300)
                }
            }
        } else {
            saveReadingScrollPosition()
            txtRootLettersCount.visibility = View.VISIBLE
            lvRootLettersAyahs.visibility = View.VISIBLE

            params.height = 0
            params.matchConstraintPercentHeight = 0.666f
            params.bottomToBottom = ConstraintLayout.LayoutParams.UNSET
            params.bottomToTop = R.id.txtRootLettersCount
            wvRootLettersGeneralMeaning.layoutParams = params

            loadRootAyahsList(etRootLetersQ.text.toString())
        }

        etRootLetersQ.bringToFront()
        btnRootLettersQ.bringToFront()
        swReadingMode.bringToFront()
        txtRootLettersHeader.bringToFront()
    }

    /** Root (Arabic, any spelling) or dictionary headword: show its detail and occurrences. */
    private fun showRoot(text: String) {
        showCandidateList(false)
        CoroutineScope(Dispatchers.Main).launch {
            val (root, entries, html, occs) = withContext(Dispatchers.IO) {
                val r = Quran.resolveRoot(text) ?: return@withContext Quadruple(null, emptyList(), null, emptyList<Word>())
                val e = Quran.getDictEntries(r)
                val h = Quran.getRootDictHtml(r)
                val o = Quran.getRootOccurrences(r)
                Quadruple(r, e, h, o)
            }

            if (root == null) {
                txtRootLettersHeader.text = text
                wvRootLettersGeneralMeaning.loadDataWithBaseURL(
                    DictHtml.BASE_URL, DictHtml.notFoundPage(text), "text/html", "UTF-8", null
                )
                txtRootLettersCount.text = getString(R.string.found_label, 0)
                lvRootLettersAyahs.adapter = null
                return@launch
            }

            val particleCat = DictHtml.getParticleCategory(root)
            txtRootLettersHeader.text = particleCat?.headword?.substringBefore(" ") ?: root
            if (!isReadingMode) {
                wvRootLettersGeneralMeaning.loadDataWithBaseURL(DictHtml.BASE_URL, html ?: "", "text/html", "UTF-8", null)
                txtRootLettersCount.text = getString(R.string.found_label, occs.size)
                lvRootLettersAyahs.adapter =
                    if (occs.isNotEmpty()) RootWordListAdapter(this@RootLettersActivity, occs.toMutableList()) else null
            } else {
                if (allDictEntries.isEmpty()) {
                    allDictEntries = withContext(Dispatchers.IO) { Quran.getAllDictEntries() }
                }
                val matchIdx = allDictEntries.indexOfFirst { it.root == root }
                if (matchIdx != -1) {
                    wvRootLettersGeneralMeaning.evaluateJavascript(
                        "var el = document.getElementById('entry-$matchIdx'); if (el) el.scrollIntoView({behavior:'smooth'});",
                        null
                    )
                }
            }
        }
    }

}
