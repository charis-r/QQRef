package com.michrohm.qqref.rootletters

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ListAdapter
import android.widget.TextView
import com.michrohm.qqref.R
import com.michrohm.qqref.quran.Ayat
import com.michrohm.qqref.quran.RootWord

class RootWordListAdapter(
    private val rootLettersActivity: RootLettersActivity, private val aList: List<RootWord>)
    : BaseAdapter() {

    override fun getCount(): Int {
        return aList.count()
    }

    override fun getItem(i: Int): Any {
        return aList[i]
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
        var wordv: View
        val item = getItem(i)
        val rootWord = item as RootWord
        convertView.id = rootWord.id
        val tvSurahAyahPos = convertView.findViewById<View>(R.id.tvSurahAyahPos) as TextView
        val tvAr = convertView.findViewById<View>(R.id.word_ar) as TextView
        val tvIna = convertView.findViewById<View>(R.id.word_ina) as TextView

        tvSurahAyahPos.text = "${rootWord.surah_ayah}:${rootWord.position}"
        tvAr.text = rootWord.arabic
        tvIna.text = rootWord.transliteration

        return convertView

    }


}
