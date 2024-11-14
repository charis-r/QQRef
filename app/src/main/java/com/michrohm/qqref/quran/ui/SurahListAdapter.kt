package com.michrohm.qqref.quran.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import com.michrohm.qqref.R
import com.michrohm.qqref.quran.SuratInfo
import com.michrohm.qqref.quran.Quran

class SurahListAdapter(
    private val context: Context
) : BaseAdapter() {

    override fun getCount(): Int {
        return Quran.SURAH_COUNT
    }

    override fun getItem(i: Int): SuratInfo {
        return Quran.getSuratInfo(context.assets, i)
    }

    override fun getItemId(i: Int): Long {
        return i.toLong()
    }

    @SuppressLint("SetTextI18n")
    override fun getView(i: Int, cv: View?, viewGroup:ViewGroup?): View {
        var convertView: View? = cv
        if (convertView == null) {
            convertView = LayoutInflater.from(context).inflate(R.layout.surahs_listview, viewGroup, false)
        }

        val suratInfo =  getItem(i) as SuratInfo

        val tvNoSurat: TextView = convertView!!.findViewById(R.id.tvNoSurat)
        val tvNamaSurat: TextView = convertView.findViewById(R.id.tvNamaSurat)
        val tvSuratInfo: TextView = convertView.findViewById(R.id.tvSuratInfo)

        tvNoSurat.text = suratInfo.id.toString()
        tvNamaSurat.text = "${suratInfo.suratName}\n${suratInfo.suratTerjemahan}"
        tvSuratInfo.text = "${suratInfo.countAyat} ayat\nJuz:${suratInfo.juz}"

        return convertView
    }

}