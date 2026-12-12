package com.michrohm.qqref.rootletters

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import com.michrohm.qqref.R
import com.michrohm.qqref.quran.LatinRoots

/** Candidate roots for a Latin word: root, short meaning, number of occurrences. */
class RootCandidateListAdapter(
    private val context: Context,
    private val cands: List<LatinRoots.Candidate>
) : BaseAdapter() {

    override fun getCount(): Int = cands.size

    override fun getItem(i: Int): LatinRoots.Candidate = cands[i]

    override fun getItemId(i: Int): Long = i.toLong()

    override fun getView(i: Int, cv: View?, parent: ViewGroup?): View {
        // ListView recycles rows: reuse convertView when given, inflate only when null.
        val v = cv ?: LayoutInflater.from(context).inflate(R.layout.rootcandidate_listview, parent, false)
        val c = cands[i]
        v.findViewById<TextView>(R.id.tvCandRoot).text = c.root
        v.findViewById<TextView>(R.id.tvCandGloss).text = c.gloss
        v.findViewById<TextView>(R.id.tvCandCount).text = c.count.toString()
        return v
    }
}
