package com.michrohm.qqref.rootletters

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import com.michrohm.qqref.R
import com.michrohm.qqref.quran.Quran
import com.michrohm.qqref.quran.Word

class RootWordListAdapter : BaseAdapter {
    private val rootLettersActivity: RootLettersActivity
    private var occs = mutableListOf<Word>()

    constructor(rootLettersActivity: RootLettersActivity, occs: MutableList<Word>) : super() {
        this.rootLettersActivity = rootLettersActivity
        this.occs = occs
    }


    override fun getCount(): Int {
        return occs.count()
    }

    override fun getItem(i: Int): Any {
        return occs[i]
    }

    override fun getItemId(i: Int): Long {
        return i.toLong()
    }

    @SuppressLint("SetTextI18n")
    override fun getView(i: Int, cv: View?, viewGroup: ViewGroup?): View {

        var convertView: View? = cv
        if (convertView == null) {
            convertView = LayoutInflater.from(rootLettersActivity)
                .inflate(R.layout.rootword_listview, viewGroup, false)
        }
        return displayBywords(convertView!!, i)

    }

    private fun displayBywords(convertView: View, i: Int): View {
        val item = getItem(i)
        val occurence = item as Word
        val tvSurahAyahPos = convertView.findViewById<View>(R.id.tvSurahAyahPos) as TextView
        val tvAr = convertView.findViewById<View>(R.id.word_ar) as TextView
        val tvIna = convertView.findViewById<View>(R.id.word_ina) as TextView

        tvSurahAyahPos.text =
            "${occurence.suraID}:${occurence.verseNumber}:${occurence.wordPosition}"

        convertView.id = occurence.id

        tvAr.text = occurence.wordAr
        tvIna.text = occurence.translateIndo
        return convertView
    }
}
