package com.michrohm.qqtab.asmaulhusna

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import com.michrohm.qqtab.*
import com.michrohm.qqtab.custom.AccordionLayout
import com.michrohm.qqtab.custom.AccordionListView

class AsmaListAdapter(
    private val context: Context,
    private val asmas: Asmas
) : BaseAdapter() {

    override fun getCount(): Int {
        return asmas.data.count()
    }

    override fun getItem(i: Int): Any {
        return asmas.data[i]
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

        val asma = getItem(i) as Asma
        val acv = convertView!!.findViewById<AccordionLayout>(R.id.accordion) as AccordionLayout
        if (acv.viewList.isEmpty()) {
            acv.addCustomView(AccordionListView(context, R.layout.asma_layout))
        }

        val title = "${asma.no} \u2192 ${asma.latin}"
        convertView.findViewById<TextView>(R.id.title).text = title
        convertView.findViewById<TextView>(R.id.tvArabic).text = asma.arab
        convertView.findViewById<TextView>(R.id.tvTranslation).text = asma.arti
/*
        if (i % 2 == 0) {
            convertView.setBackgroundColor(Color.argb(128, 0, 64, 0))
        }

 */

        return convertView
    }

}