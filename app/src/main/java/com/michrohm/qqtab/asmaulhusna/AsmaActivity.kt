package com.michrohm.qqtab.asmaulhusna

import android.content.Context
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.ListView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.michrohm.qqtab.CrashHandler
import com.michrohm.qqtab.quran.Quran
import com.michrohm.qqtab.R
import com.michrohm.qqtab.custom.AccordionLayout
import com.michrohm.qqtab.databinding.ActivityAsmaBinding

class AsmaActivity : AppCompatActivity() {
    val context: Context = this
    private lateinit var binding: ActivityAsmaBinding


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AsmaulHusna.loadAsmas(context.assets)

        binding = ActivityAsmaBinding.inflate(layoutInflater)
        val listAdapter = AsmaListAdapter(this, AsmaulHusna.asmas)
        binding.asmaListView.adapter = listAdapter

        binding.etPencarian.setOnKeyListener(View.OnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_UP) {
                findMatching()
                return@OnKeyListener false
            }
            false
        })

        binding.btnGo.setOnClickListener { findMatching() }

        Thread.setDefaultUncaughtExceptionHandler(CrashHandler())
        setContentView(binding.root)
    }

    private fun findMatching() {
        val q = binding.etPencarian.text.toString()
            .replace(" ", "")
            .replace("-", "")
            .replace("yangmaha", "", true)
        var maxSim = 0.0
        var no = 0
        AsmaulHusna.asmas.data.forEach {
            val hh = ArrayList<Double>()
            hh.add(Quran.findSimilarity(it.no.toString(), q))
            hh.add(Quran.findSimilarity(it.latin, q))
            hh.add(
                Quran.findSimilarity(
                    it.arti.replace(" ", "")
                        .replace("yangmaha", "", true), q
                )
            )
            val r = hh.max()
            if (r > maxSim) {
                maxSim = r
                no = it.no
            }
        }
        if (maxSim > 0.6) {
            val n = AsmaulHusna.asmas.data[no - 1]
            binding.asmaListView.setSelection(no - 1)
            binding.asmaListView.setItemChecked(no - 1, true)
            val v = getViewByPosition(no - 1, binding.asmaListView)
            if (v != null) {
                val av: AccordionLayout = v.findViewById(R.id.accordion)
                if(!av.viewList[0].isExpanded()) {
                    av.viewList[0].expand()
                }
                Toast.makeText(this, n.latin, Toast.LENGTH_LONG).show()
            }
        }
    }


    private fun getViewByPosition(pos: Int, listView: ListView): View? {
        val firstListItemPosition: Int = listView.firstVisiblePosition
        val lastListItemPosition: Int = firstListItemPosition + listView.childCount - 1
        return if (pos < firstListItemPosition || pos > lastListItemPosition) {
            listView.adapter.getView(pos, null, listView)
        } else {
            val childIndex = pos - firstListItemPosition
            listView.getChildAt(childIndex)
        }
    }
}