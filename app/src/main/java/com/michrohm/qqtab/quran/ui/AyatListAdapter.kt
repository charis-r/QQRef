package com.michrohm.qqtab.quran.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import androidx.constraintlayout.helper.widget.Flow
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.ViewCompat
import com.michrohm.qqtab.R
import com.michrohm.qqtab.quran.Ayat
import com.michrohm.qqtab.quran.Quran.Companion.getNamaSurat
import com.michrohm.qqtab.quran.Quran.Companion.lattoarnum
import com.michrohm.qqtab.quran.byword
import kotlin.jvm.internal.Intrinsics

class AyatListAdapter(
    private val context: Context,
    private val ayahs: ArrayList<Ayat>,
    private val isbw: Boolean = false) : BaseAdapter() {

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

    private fun displayList(convertView: View, i: Int): View {
        val item = getItem(i)
        Intrinsics.checkNotNull(
            item,
            "null cannot be cast to non-null type com.michrohm.qqtab.quran.Ayat"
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
            tvLabelAyat.text = getNamaSurat(ayah.suraID) + '(' + ayah.suraID + "):" + ayah.ayaNumber
        }
        var arnum = ""
        if (ayah.ayaNumber > 0) {
            arnum = '('.toString() + lattoarnum(ayah.ayaNumber) + ')'
        }
        tvArabic.text = ayah.ayaText + arnum
        tvTranslation.text = ayah.translationAyaText
        return convertView
    }

    private fun displayBywords(convertView: View, i: Int): View {
        var wordv: View
        val view = convertView
        val item = getItem(i)
        Intrinsics.checkNotNull(
            item,
            "null cannot be cast to non-null type com.michrohm.qqtab.quran.Ayat"
        )
        val ayah = item as Ayat
        Intrinsics.checkNotNull(convertView)
        val cl = view.findViewById<View>(R.id.mainflow) as ConstraintLayout
        val lf = view.findViewById<View>(R.id.fl) as Flow
        val newIds = ArrayList<Int>()
        var arnum = ""
        if (ayah.ayaNumber > 0) {
            arnum = '('.toString() + lattoarnum(ayah.ayaNumber) + ')'
        }
        var i2 = 0
        for (w in ayah.words!!) {
            val id = ViewCompat.generateViewId()
            newIds.add(id)
            i2++
            if (i2 == ayah.words.size) {
                wordv = render1(
                    id,
                    byword(
                        w!!._id,
                        w!!.verse_id,
                        w.words_id,
                        w.words_ar + arnum,
                        w.translate_indo
                    ),
                    cl,
                    this.isbw
                )
            } else {
                Intrinsics.checkNotNullExpressionValue(w, "w")
                Intrinsics.checkNotNullExpressionValue(cl, "cl")
                wordv = render1(id, w!!, cl, this.isbw)
            }
            cl.addView(wordv)
            val i3 = i
        }
        newIds.add(ViewCompat.generateViewId())
        lf.visibility = View.INVISIBLE
        lf.referencedIds = newIds.toIntArray()
        lf.visibility = View.VISIBLE
        val findViewById = view.findViewById<View>(R.id.tvLabelAyat)
        Intrinsics.checkNotNullExpressionValue(
            findViewById,
            "convertView!!.findViewById(R.id.tvLabelAyat)"
        )
        val tvLabelAyat = findViewById as TextView
        val findViewById2 = view.findViewById<View>(R.id.tvTranslation)
        Intrinsics.checkNotNullExpressionValue(
            findViewById2,
            "convertView.findViewById(R.id.tvTranslation)"
        )
        val tvTranslation = findViewById2 as TextView
        if (ayah.suraID == 0) {
            tvLabelAyat.text = ""
        } else {
            tvLabelAyat.text = getNamaSurat(ayah.suraID) + '(' + ayah.suraID + "):" + ayah.ayaNumber
        }
        tvTranslation.text = ayah.translationAyaText
        return view
    }

    fun render1(id: Int, w: byword, cl: ConstraintLayout?, isbw2: Boolean): View {
        Intrinsics.checkNotNullParameter(w, "w")
        Intrinsics.checkNotNullParameter(cl, "cl")
        val wordv: View = LayoutInflater.from(this.context).inflate(R.layout.word, cl, false)
        val tv_ar = wordv.findViewById<View>(R.id.word_ar) as TextView
        val tv_ina = wordv.findViewById<View>(R.id.word_ina) as TextView
        wordv.id = id
        tv_ar.setText(w.words_ar)
        tv_ar.textSize = 24.0f
        tv_ina.text = ""
        tv_ina.textSize = 0.0f
        tv_ar.setPadding(5, 3, 0, 3)
        if (isbw2) {
            tv_ina.setText(w.translate_indo)
            tv_ina.textSize = 14.0f
        }
        tv_ina.setPadding(5, 3, 0, 3)
        Intrinsics.checkNotNullExpressionValue(wordv, "wordv")
        return wordv
    }

    fun getView1(i: Int, cv: View?, viewGroup: ViewGroup?): View? {
        var convertView = cv
        if (convertView == null) {
            convertView =
                LayoutInflater.from(this.context).inflate(R.layout.ayahs_listview, viewGroup, false)
        }
        val item = getItem(i)
        Intrinsics.checkNotNull(
            item,
            "null cannot be cast to non-null type com.michrohm.qqtab.quran.Ayat"
        )
        val ayah = item as Ayat
        Intrinsics.checkNotNull(convertView)
        val findViewById = convertView!!.findViewById<View>(R.id.tvLabelAyat)
        Intrinsics.checkNotNullExpressionValue(
            findViewById,
            "convertView!!.findViewById(R.id.tvLabelAyat)"
        )
        val tvLabelAyat = findViewById as TextView
        val findViewById2 = convertView!!.findViewById<View>(R.id.tvArabic)
        Intrinsics.checkNotNullExpressionValue(
            findViewById2,
            "convertView.findViewById(R.id.tvArabic)"
        )
        val tvArabic = findViewById2 as TextView
        val findViewById3 = convertView!!.findViewById<View>(R.id.tvTranslation)
        Intrinsics.checkNotNullExpressionValue(
            findViewById3,
            "convertView.findViewById(R.id.tvTranslation)"
        )
        val tvTranslation = findViewById3 as TextView
        if (ayah.suraID == 0) {
            tvLabelAyat.text = ""
        } else {
            tvLabelAyat.text = getNamaSurat(ayah.suraID) + '(' + ayah.suraID + "):" + ayah.ayaNumber
        }
        var arnum = ""
        if (ayah.ayaNumber > 0) {
            arnum = '('.toString() + lattoarnum(ayah.ayaNumber) + ')'
        }
        tvArabic.text = ayah.ayaText + arnum
        tvTranslation.text = ayah.translationAyaText
        return convertView
    }
}