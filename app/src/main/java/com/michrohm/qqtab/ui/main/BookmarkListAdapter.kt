package com.michrohm.qqtab.ui.main

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import com.michrohm.qqtab.*
import com.michrohm.qqtab.ui.custom.AccordionLayout

class BookmarkListAdapter(
    private val context: Context,
    private val bookmarks: Bookmarks
) : BaseAdapter() {

    override fun getCount(): Int {
        return bookmarks.data.count()
    }

    override fun getItem(i: Int): Any {
        return bookmarks.data[i]
    }

    override fun getItemId(i: Int): Long {
        return i.toLong()
    }

    @SuppressLint("SetTextI18n")
    override fun getView(i: Int, cv: View?, viewGroup: ViewGroup?): View {

        var convertView: View? = cv
        if (convertView == null)
            convertView =
                LayoutInflater.from(context).inflate(R.layout.bookmarks_list_item, viewGroup, false)

        val bm = getItem(i) as Bookmark
        val acv = convertView!!.findViewById<AccordionLayout>(R.id.accordion) as AccordionLayout
        if(acv.viewList.count()==0) {
            acv.addCustomView(AyatView(context, bm))
        }
        //val av = AyatView(context, bm)

        if (bm != null) {
            var tvLabelAyat = if (bm.ayat.suraID == 0) {
                ""
            } else {
                "${Quran.getNamaSurat(bm.ayat.suraID)}(${bm.ayat.suraID}):${bm.ayat.ayaNumber}"
            }
            val title = "${bm.description} $tvLabelAyat"
            convertView.findViewById<TextView>(R.id.title).text = title
            convertView.findViewById<TextView>(R.id.tvArabic).text = bm.ayat.ayaText
            convertView.findViewById<TextView>(R.id.tvTranslation).text = bm.ayat.translationAyaText
        }
        if(i % 2 ==0) {
            convertView.setBackgroundColor(Color.argb(128,0, 64,0));
        }

        return convertView
    }

}