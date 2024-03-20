package com.michrohm.qqtab.quran.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import com.michrohm.qqtab.quran.Ayat
import com.michrohm.qqtab.quran.Quran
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
    override fun getView(i: Int, cv: View?, viewGroup:ViewGroup?): View {

        var convertView: View? = cv
        if (convertView == null)
            convertView = LayoutInflater.from(context).inflate(R.layout.ayahs_listview, viewGroup, false)

        val ayah =  getItem(i) as Ayat

        val tvLabelAyat: TextView = convertView!!.findViewById(R.id.tvLabelAyat)
        val tvArabic: TextView = convertView.findViewById(R.id.tvArabic)
        val tvTranslation: TextView = convertView.findViewById(R.id.tvTranslation)
        if(ayah.suraID == 0) {
            tvLabelAyat.text = ""
        }else {
            tvLabelAyat.text =
                "${Quran.getNamaSurat(ayah.suraID)}(${ayah.suraID}):${ayah.ayaNumber}"
        }
        var arnum = ""
        if(ayah.ayaNumber > 0)
            arnum = "(${Quran.lattoarnum(ayah.ayaNumber)})"
        tvArabic.text = "${ayah.ayaText}${arnum}"
        tvTranslation.text = ayah.translationAyaText

        return convertView
    }
}