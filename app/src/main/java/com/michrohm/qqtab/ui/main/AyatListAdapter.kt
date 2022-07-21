package com.michrohm.qqtab.ui.main

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import com.michrohm.qqtab.Ayat
import com.michrohm.qqtab.Quran
import com.michrohm.qqtab.R

class AyatListAdapter(
    private val context: Context,
    private val ayahs: ArrayList<Ayat>) : BaseAdapter() {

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
    override fun getView(i: Int, convertView: View?, viewGroup:ViewGroup?): View {

        var convertView: View? = convertView
        if (convertView == null)
            convertView = LayoutInflater.from(context).inflate(R.layout.ayahs_listview, viewGroup, false)

        val ayah =  getItem(i) as Ayat

        val tvLabelAyat = convertView!!.findViewById(R.id.tvLabelAyat) as TextView
        val tvArabic = convertView.findViewById(R.id.tvArabic) as TextView
        val tvTranslation = convertView.findViewById(R.id.tvTranslation) as TextView
        if(ayah.suraID == 0) {
            tvLabelAyat.text = ""
        }else {
            tvLabelAyat.text =
                "${Quran.getNamaSurat(ayah.suraID)}(${ayah.suraID}):${ayah.ayaNumber}"
        }
        tvArabic.text = ayah.ayaText
        tvTranslation.text = ayah.translationAyaText

        return convertView
    }

}