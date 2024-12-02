package com.michrohm.qqref.quran.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import com.michrohm.qqref.R
import com.michrohm.qqref.quran.Quran
import com.michrohm.qqref.quran.SuratInfo

class SurahListAdapter(
    private val context: Context
) : BaseAdapter() {

    override fun getCount(): Int {
        return Quran.SURAH_COUNT
    }

    override fun getItem(i: Int): SuratInfo {
        return Quran.getSuratInfo(i)
    }

    override fun getItemId(i: Int): Long {
        return i.toLong()
    }

    @SuppressLint("SetTextI18n")
    override fun getView(i: Int, cv: View?, viewGroup: ViewGroup?): View {
        var convertView: View? = cv
        if (convertView == null) {
            convertView =
                LayoutInflater.from(context).inflate(R.layout.surahs_listview, viewGroup, false)
        }

        val suratInfo = getItem(i)

        val tvNoSurat: TextView = convertView!!.findViewById(R.id.tvNoSurat)
        val tvNamaSurat: TextView = convertView.findViewById(R.id.tvNamaSurat)
        val tvSuratInfo: TextView = convertView.findViewById(R.id.tvSuratInfo)

        tvNoSurat.text = suratInfo.id.toString()
        tvNamaSurat.text = "${suratInfo.suratname}\n${suratInfo.suratterjemahan}"
        tvSuratInfo.text = "${suratInfo.countayat} ayat\nJuz:${suratInfo.juz}"

        return convertView
    }

}