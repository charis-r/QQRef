package com.michrohm.qqtab.ui.main

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import com.michrohm.qqtab.Quran
import com.michrohm.qqtab.R

class SurahListAdapter(
    private val context: Context,
    private val quran: Quran) : BaseAdapter() {

    override fun getCount(): Int {
        return quran.suratInfos!!.data.size
    }

    override fun getItem(i: Int): Any {
        return quran.suratInfos!!.data[i]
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

        val suratInfo =  getItem(i) as com.michrohm.qqtab.SuratInfo


        val tvNoSurat = convertView!!.findViewById(R.id.tvNoSurat) as TextView
        val tvNamaSurat = convertView.findViewById(R.id.tvNamaSurat) as TextView
        val tvSuratInfo = convertView.findViewById(R.id.tvSuratInfo) as TextView

        tvNoSurat.text = suratInfo.id.toString()
        tvNamaSurat.text = "${suratInfo.suratName}\n${suratInfo.suratTerjemahan}"
        tvSuratInfo.text = "${suratInfo.countAyat} ayat\nJuz:${suratInfo.juz}"



        return convertView
    }

}