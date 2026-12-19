package com.michrohm.qqref.quran.ui

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.BaseAdapter
import android.widget.TextView
import androidx.constraintlayout.helper.widget.Flow
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.michrohm.qqref.R
import com.michrohm.qqref.quran.Ayat
import com.michrohm.qqref.quran.DictHtml
import com.michrohm.qqref.quran.Quran
import com.michrohm.qqref.quran.Quran.Companion.getNamaSurat
import com.michrohm.qqref.quran.Quran.Companion.lattoarnum
import com.michrohm.qqref.quran.Word
import com.michrohm.qqref.rootletters.RootLettersActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.jvm.internal.Intrinsics


class AyatListAdapter(
    private val context: Context,
    private val ayahs: ArrayList<Ayat>,
    private val isbw: Boolean = false,
    private val nokata: Int = -1,
    private val coroutineScope: CoroutineScope

) : BaseAdapter() {

    override fun getCount(): Int {
        return ayahs.count()
    }

    override fun getItem(i: Int): Any {
        return ayahs[i]
    }

    override fun getItemId(i: Int): Long {
        return i.toLong()
    }

    @SuppressLint("SetTextI18n")
    override fun getView(i: Int, cv: View?, viewGroup:ViewGroup?): View {

        var convertView: View? = cv
        if (this.isbw) {
            if (convertView == null) {
                convertView = LayoutInflater.from(this.context)
                    .inflate(R.layout.bywords_listview, viewGroup, false)
            }
            return displayBywords(convertView!!, i)
        }
        if (convertView == null) {
            convertView =
                LayoutInflater.from(this.context).inflate(R.layout.ayahs_listview, viewGroup, false)
        }
        return displayList(convertView!!, i)
    }

    @SuppressLint("SetTextI18n")
    private fun displayList(convertView: View, i: Int): View {
        val item = getItem(i)
        Intrinsics.checkNotNull(
            item,
            "null cannot be cast to non-null type com.michrohm.qqref.quran.Ayat"
        )
        val ayah = item as Ayat
        Intrinsics.checkNotNull(convertView)
        val findViewById = convertView.findViewById<View>(R.id.tvLabelAyat)
        Intrinsics.checkNotNullExpressionValue(
            findViewById,
            "convertView!!.findViewById(R.id.tvLabelAyat)"
        )
        val tvLabelAyat = findViewById as TextView
        val findViewById2 = convertView.findViewById<View>(R.id.tvArabic)
        Intrinsics.checkNotNullExpressionValue(
            findViewById2,
            "convertView.findViewById(R.id.tvArabic)"
        )
        val tvArabic = findViewById2 as TextView
        val findViewById3 = convertView.findViewById<View>(R.id.tvTranslation)
        Intrinsics.checkNotNullExpressionValue(
            findViewById3,
            "convertView.findViewById(R.id.tvTranslation)"
        )
        val tvTranslation = findViewById3 as TextView
        if (ayah.suraID == 0) {
            tvLabelAyat.text = ""
        } else {
            tvLabelAyat.text = "${getNamaSurat(ayah.suraID)}(${ayah.suraID}):${ayah.ayaNumber}"
        }
        var arnum = ""
        if (ayah.ayaNumber > 0) {
            arnum = '('.toString() + lattoarnum(ayah.ayaNumber) + ')'
        }
        tvArabic.text = "${ayah.ayaText}$arnum"
        tvTranslation.text = ayah.translationAyaText
        return convertView
    }

    @SuppressLint("SetTextI18n")
    private fun displayBywords(convertView: View, i: Int): View {
        var wordv: View
        val item = getItem(i)
        Intrinsics.checkNotNull(
            item,
            "null cannot be cast to non-null type com.michrohm.qqref.quran.Ayat"
        )
        val ayah = item as Ayat
        Intrinsics.checkNotNull(convertView)
        val cl = convertView.findViewById<View>(R.id.mainflow) as ConstraintLayout
        val lf = convertView.findViewById<View>(R.id.fl) as Flow
        val tvLabelAyat = convertView.findViewById<View>(R.id.tvLabelAyat) as TextView
        val tvTranslation = convertView.findViewById<View>(R.id.tvTranslation) as TextView

        val viewsToRemove = ArrayList<View>()
        for (idx in 0 until cl.childCount) {
            val child = cl.getChildAt(idx)
            if (child != tvLabelAyat && child != lf && child != tvTranslation) {
                viewsToRemove.add(child)
            }
        }
        for (v in viewsToRemove) {
            cl.removeView(v)
        }

        val newIds = ArrayList<Int>()
        var arnum = ""
        if (ayah.ayaNumber > 0) {
            arnum = '('.toString() + lattoarnum(ayah.ayaNumber) + ')'
        }
        var i2 = 0
        for (w in ayah.words) {
            val id = View.generateViewId()
            newIds.add(id)
            i2++
            if (i2 == ayah.words.size) {
                wordv = render1(
                    id,
                    Word(
                        w.id,
                        w.suraID,
                        w.verseNumber,
                        w.wordPosition,
                        wordAr = w.wordAr + arnum,
                        w.rootLetters,
                        w.translateIndo
                    ),
                    cl,
                    this.isbw
                )
            } else {
                Intrinsics.checkNotNullExpressionValue(w, "w")
                Intrinsics.checkNotNullExpressionValue(cl, "cl")
                wordv = render1(id, w, cl, this.isbw)
            }
            cl.addView(wordv)
        }
        newIds.add(View.generateViewId())
        lf.visibility = View.INVISIBLE
        lf.referencedIds = newIds.toIntArray()
        lf.visibility = View.VISIBLE
        if (ayah.suraID == 0) {
            tvLabelAyat.text = ""
        } else {
            tvLabelAyat.text = "${getNamaSurat(ayah.suraID)}(${ayah.suraID}):${ayah.ayaNumber}"
        }
        tvTranslation.text = ayah.translationAyaText
        return convertView
    }

    private var activeRedTv: TextView? = null

    @SuppressLint("ClickableViewAccessibility")
    private fun render1(id: Int, w: Word, cl: ConstraintLayout?, isbw2: Boolean): View {
        Intrinsics.checkNotNullParameter(w, "w")
        Intrinsics.checkNotNullParameter(cl, "cl")
        val wordv: View = LayoutInflater.from(this.context).inflate(R.layout.word, cl, false)
        val tvAr = wordv.findViewById<View>(R.id.word_ar) as TextView
        val tvIna = wordv.findViewById<View>(R.id.word_ina) as TextView
        val defaultTextColor = tvAr.currentTextColor

        wordv.id = id
        tvAr.text = w.wordAr
        if (w.id == nokata || (nokata in 1..50 && w.wordPosition == nokata)) {
            tvAr.setTextColor(ContextCompat.getColor(context, R.color.red))
            activeRedTv = tvAr
        }
        tvAr.textSize = 24.0f
        tvIna.text = ""
        tvIna.textSize = 0.0f
        tvAr.setPadding(5, 3, 0, 3)
        if (isbw2) {
            tvIna.text = w.translateIndo
            tvIna.textSize = 14.0f
        }
        tvIna.setPadding(5, 3, 0, 3)
        Intrinsics.checkNotNullExpressionValue(wordv, "wordv")

        wordv.setOnLongClickListener {
            if (activeRedTv != null && activeRedTv != tvAr) {
                activeRedTv?.setTextColor(defaultTextColor)
            }
            tvAr.setTextColor(ContextCompat.getColor(context, R.color.red))
            activeRedTv = tvAr
            showRootDlg(w)
            true
        }

        wordv.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    v.setBackgroundColor(ContextCompat.getColor(context, R.color.highlight_color))
                    v.animate().scaleX(1.1f).scaleY(1.1f).setDuration(100).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    v.setBackgroundColor(ContextCompat.getColor(context, R.color.normal_color))
                    v.animate().scaleX(1f).scaleY(1f).setDuration(100).start()
                }
            }
            false
        }
        return wordv
    }

    private fun showRootDlg(w: Word) {
        val rootLetters = w.rootLetters.toString()
        val builder = AlertDialog.Builder(this.context)
        val dialogLayout = LayoutInflater.from(this.context).inflate(R.layout.dialog_root, null)
        val tvDialogWordAr = dialogLayout.findViewById<TextView>(R.id.tvDialogWordAr)
        val tvDialogWordIna = dialogLayout.findViewById<TextView>(R.id.tvDialogWordIna)
        val tvRootLettersLabel = dialogLayout.findViewById<TextView>(R.id.tvRootLettersLabel)
        val tvRootLetters = dialogLayout.findViewById<TextView>(R.id.tvRootLetters)
        val wvGeneralMeaning = dialogLayout.findViewById<WebView>(R.id.wvGeneralMeaning)

        tvDialogWordAr?.text = w.wordAr
        tvDialogWordIna?.text = "${w.translateIndo} ${w.suraID}:${w.verseNumber}:${w.wordPosition}"

        wvGeneralMeaning.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        // Half the screen height. Done in code because a dialog's content has no fixed-size
        // parent, so a percentage in the XML layout would have nothing to measure against.
        wvGeneralMeaning.layoutParams.height = context.resources.displayMetrics.heightPixels / 2
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(wvGeneralMeaning.getSettings(), true)
            }
        }
        val btnRootGo = dialogLayout.findViewById<TextView>(R.id.btnRootGo)
        val particleCat = DictHtml.getParticleCategory(rootLetters)
        if (particleCat != null) {
            tvRootLettersLabel.text = when (particleCat.code) {
                "-1", "-7" -> "Seruan:"
                "-2" -> "Kata Ganti:"
                "-3" -> "Kata Tanya:"
                "-6" -> "Pembuka Surah:"
                else -> "Kunci:"
            }
            //tvRootLetters.text = particleCat.headword.substringBefore(" ")
            val regex = Regex("""\p{IsArabic}[\s\S]*\p{IsArabic}|\p{IsArabic}""")
            val result = regex.find(particleCat.grammarType)?.value
            tvRootLetters.text = result
        } else {
            tvRootLettersLabel.text = "Akar:"
            tvRootLetters.text = if (rootLetters.startsWith("-")) "-" else rootLetters
        }

        // Pre-render HTML and load into WebView before showing the dialog to avoid a blank frame
        val morphSegments = Quran.getWordMorphology(w.suraID, w.verseNumber, w.wordPosition)
        var html = Quran.getRootDictHtml(rootLetters, withGlosses = true)
        if (morphSegments.isNotEmpty()) {
            html = DictHtml.prependMorphology(html, morphSegments)
        }
        wvGeneralMeaning.loadDataWithBaseURL(DictHtml.BASE_URL, html, "text/html", "UTF-8", null)

        builder.setView(dialogLayout)
        val dlg = builder.show()
        btnRootGo.setOnClickListener {
            dlg.dismiss()
            val intent = Intent(this.context, RootLettersActivity::class.java)
            intent.putExtra("qry", rootLetters)
            this.context.startActivity(intent)
        }
        DictHtml.handleWordLinks(wvGeneralMeaning, context) { dlg.dismiss() }
    }

}
