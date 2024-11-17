package com.michrohm.qqref.quran.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import com.michrohm.qqref.*
import com.michrohm.qqref.custom.AccordionListView
import com.michrohm.qqref.custom.AccordionLayout
import com.michrohm.qqref.quran.Bookmark
import com.michrohm.qqref.quran.Bookmarks
import com.michrohm.qqref.quran.Quran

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
        val acv: AccordionLayout = convertView!!.findViewById(R.id.accordion)
        if (acv.viewList.isEmpty()) {
            acv.addCustomView(AccordionListView(context, R.layout.ayat_layout))
        }


        val tvLabelAyat = if (bm.ayat.surahid == 0) {
            ""
        } else {
            "${Quran.getNamaSurat(bm.ayat.surahid)}(${bm.ayat.surahid}):${bm.ayat.ayahnumber}"
        }
        val title = "${bm.description} \u2192 $tvLabelAyat"
        convertView.findViewById<TextView>(R.id.title).text = title
        var arnum = ""
        if(bm.ayat.ayahnumber > 0)
            arnum = "(${Quran.lattoarnum(bm.ayat.ayahnumber)})"
        convertView.findViewById<TextView>(R.id.tvArabic).text = "${bm.ayat.ayahar}${arnum}"
        convertView.findViewById<TextView>(R.id.tvTranslation).text = bm.ayat.translateindo

        if (i % 2 == 0) {
            convertView.setBackgroundColor(Color.argb(128, 0, 64, 0))
        }

        return convertView
    }
}