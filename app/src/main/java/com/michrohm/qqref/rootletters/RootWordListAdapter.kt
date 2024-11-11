package com.michrohm.qqref.rootletters

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import com.michrohm.qqref.R
import com.michrohm.qqref.quran.Quran
import com.michrohm.qqref.quran.RootWord

class RootWordListAdapter(
    private val rootLettersActivity: RootLettersActivity, private val aList: List<String>)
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
        val occurence = item as String
        val tvSurahAyahPos = convertView.findViewById<View>(R.id.tvSurahAyahPos) as TextView
        val tvAr = convertView.findViewById<View>(R.id.word_ar) as TextView
        val tvIna = convertView.findViewById<View>(R.id.word_ina) as TextView

        tvSurahAyahPos.text = occurence

        val sp = occurence.split(":")
        convertView.id = sp[0].toInt()
        val word = Quran.words?.find {x -> x.surah_id == sp[0].toInt() &&
                x.verseNumber == sp[1].toInt()
                && x.words_id == sp[2].toInt() }
        if(word != null) {
            tvAr.text = word.words_ar
            tvIna.text = word.translate_indo
        }

        return convertView

    }


}
