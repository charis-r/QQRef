package com.michrohm.qqtab.quran.ui

import android.os.Bundle
import android.view.ContextMenu
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.core.view.forEach
import androidx.fragment.app.Fragment
import android.util.Log
import com.michrohm.qqtab.R
import com.michrohm.qqtab.databinding.FragmentSuratBinding
import com.michrohm.qqtab.databinding.FragmentSuratBinding.inflate
import com.michrohm.qqtab.quran.Ayat
import com.michrohm.qqtab.quran.Quran
import com.michrohm.qqtab.quran.QuranActivity
import com.michrohm.qqtab.quran.byword


class SuratFragment : Fragment() {
    private var _binding: FragmentSuratBinding? = null
    private var noSurat: Int = 0

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        noSurat = arguments?.getInt(ARG_SECTION_NUMBER) ?: 1
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = inflate(inflater, container, false)

        registerForContextMenu(binding.ayahsListView)
        binding.ayahsListView.setOnCreateContextMenuListener(this)
        binding.swPerkata1.setOnCheckedChangeListener ({ _ , isChecked ->
            val lv = binding.ayahsListView
            try {
                var topItem = lv.adapter.getItem(lv.getFirstVisiblePosition()) as Ayat
                val noAyat = topItem.ayaNumber

                displaySurat(noSurat, noAyat + 1)
            } catch (ex: Exception){
                Log.d("msg", ex.message!!.toString())
            }
        })

        val root = binding.root
        displaySurat(noSurat, 1)

        return root
    }

    private fun displaySurat(no: Int, noAyat: Int) {
        noSurat = no
        val isbw: Boolean = _binding!!.swPerkata1.isChecked()
        val context = context as QuranActivity
        Quran.loadNamaSurats(context.assets)

        val ayahList = binding.ayahsListView
        if (noSurat in 1..114) {
            val suratInfo = Quran.suratInfos!!.data[no - 1]
            val query = "${suratInfo.id}:1-${suratInfo.countAyat}"

            val aList = Quran.loadAyahsList(context.assets, query)
            if (!(aList[0].suraID == 1 || aList[0].suraID == 9)) {
                val byword = byword(0, 0, 0, "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ", "")
                val words: ArrayList<byword> = ArrayList<byword>()
                words.add(byword)
                aList.add(
                    0,
                    Ayat(
                        0,
                        0,
                        "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ",
                        0,
                        0,
                        0,
                        "Dengan nama Allah Yang Maha Pengasih lagi Maha Penyayang.",
                        words
                    )
                )
            }

            val ayahAdapter = AyatListAdapter(context, aList,isbw)
            ayahList.adapter = ayahAdapter
            ayahList.setSelection(noAyat - 1)
            ayahList.setItemChecked(noAyat - 1, true)
        }
    }


    override fun onCreateContextMenu(
        menu: ContextMenu,
        v: View,
        menuInfo: ContextMenu.ContextMenuInfo?
    ) {
        super.onCreateContextMenu(menu, v, menuInfo)
        val context = context as QuranActivity
        val inflater = context.menuInflater
        inflater.inflate(R.menu.ayat_menu, menu)
        menu.forEach { menuItem ->
            menuItem.setOnMenuItemClickListener { onContextItemSelected(it) }
        }
    }

    override fun onContextItemSelected(item: MenuItem): Boolean {
        val context = context as QuranActivity
        return context.processItemSelected(binding.ayahsListView, item)
    }

    companion object {

        private const val ARG_SECTION_NUMBER = "section_number"

        @JvmStatic
        fun newInstance(sectionNumber: Int): SuratFragment {
            return SuratFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_SECTION_NUMBER, sectionNumber)
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    fun gotoSurat(noSurat: Int, noAyat: Int) {
        //Toast.makeText(context, "Pilih surat $position", Toast.LENGTH_LONG).show()
        displaySurat(noSurat, noAyat)
    }
}