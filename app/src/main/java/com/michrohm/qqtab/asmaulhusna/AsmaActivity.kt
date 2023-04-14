package com.michrohm.qqtab.asmaulhusna

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.ListView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.get
import com.michrohm.qqtab.CrashHandler
import com.michrohm.qqtab.Quran
import com.michrohm.qqtab.R
import com.michrohm.qqtab.custom.AccordionLayout
import com.michrohm.qqtab.custom.AccordionListView
import com.michrohm.qqtab.databinding.ActivityAsmaBinding

class AsmaActivity : AppCompatActivity() {
    val context: Context = this
    private lateinit var binding: ActivityAsmaBinding


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AsmaulHusna.loadAsmas(context.assets)

        binding = ActivityAsmaBinding.inflate(layoutInflater)
        if (AsmaulHusna.asmas != null) {
            val listAdapter = AsmaListAdapter(this, AsmaulHusna.asmas)
            binding.asmaListView.setAdapter(listAdapter)
        }

        binding.btnGo.setOnClickListener {
            val q = binding.etPencarian.text.toString()
                .replace(" ","")
                .replace("-","")
                .replace("yangmaha","", true)
            var maxSim = 0.0
            var no = 0
            AsmaulHusna.asmas.data.forEach {
                val hh = ArrayList<Double>()
                hh.add(Quran.findSimilarity(it.no.toString(), q))
                hh.add(Quran.findSimilarity(it.latin, q))
                hh.add( Quran.findSimilarity(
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
                if(v != null) {
                    val av = v.findViewById(R.id.accordion) as AccordionLayout
                    av.viewList[0].expand()
                    Toast.makeText(this, "${n.latin}", Toast.LENGTH_LONG).show()
                }
            }
        }

        Thread.setDefaultUncaughtExceptionHandler(CrashHandler(context))
        setContentView(binding.root)
    }

    fun getViewByPosition(pos: Int, listView: ListView): View? {
        val firstListItemPosition: Int = listView.getFirstVisiblePosition()
        val lastListItemPosition: Int = firstListItemPosition + listView.getChildCount() - 1
        return if (pos < firstListItemPosition || pos > lastListItemPosition) {
            listView.getAdapter().getView(pos, null, listView)
        } else {
            val childIndex = pos - firstListItemPosition
            listView.getChildAt(childIndex)
        }
    }
}