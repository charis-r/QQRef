package com.michrohm.qqtab.ui.main

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.*
import android.widget.AdapterView.AdapterContextMenuInfo
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.michrohm.qqtab.Ayat
import com.michrohm.qqtab.MainActivity
import com.michrohm.qqtab.Quran
import com.michrohm.qqtab.R
import com.michrohm.qqtab.databinding.FragmentSuratBinding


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
        _binding = FragmentSuratBinding.inflate(inflater, container, false)
        registerForContextMenu(binding.ayahsListView)
        val root = binding.root
        displaySurat(noSurat, 1)

        return root
    }

    private fun displaySurat(no: Int, noAyat: Int) {
        noSurat = no
        val context = context as MainActivity
        Quran.loadNamaSurats(context.assets)

        val ayahList = binding.ayahsListView
        if (noSurat in 1..114) {
            val suratInfo = Quran.quran.suratInfos!!.data[no - 1]
            val query = "${suratInfo.id}:1-${suratInfo.countAyat}"

            val aList = Quran.loadAyahsList(context.assets, query)
            if (!(aList[0].suraID == 1 || aList[0].suraID == 9)) {
                val b = Ayat(
                    0, 0, "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ",
                    0, 0, 0,
                    "Dengan nama Allah Yang Maha Pengasih lagi Maha Penyayang."
                )
                aList.add(0, b)
            }

            val ayahAdapter = AyatListAdapter(context, aList)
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
        val context = context as MainActivity
        val inflater = context.menuInflater
        inflater.inflate(R.menu.ayat_menu, menu)
    }


    override fun onContextItemSelected(item: MenuItem): Boolean {
        if (!getUserVisibleHint()) return false

        val context = context as MainActivity
        val listView = binding.ayahsListView
        val menuinfo = item.menuInfo as AdapterContextMenuInfo
        val selectpos = menuinfo.position //position in the adapter
        val obj = listView.getItemAtPosition(selectpos)
        var ayat: Ayat? = null
        if (obj is Ayat) {
            ayat = obj
        }
        if (ayat != null) {
            if (item.title == "Copy") {
                val txt = "${ayat!!.ayaText}\r\n" +
                        "${ayat!!.translationAyaText}\r\n" +
                        "(${Quran.getNamaSurat(ayat!!.suraID)} ${ayat!!.suraID}:${ayat!!.ayaNumber})"
                val clipboardManager =
                    context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clipData = ClipData.newPlainText("text", txt)
                clipboardManager.setPrimaryClip(clipData)
                Toast.makeText(context, "text copied to clipboard", Toast.LENGTH_LONG).show()
            } else if (item.title == "Bookmark") {
                if (Quran.bookMarks.isNullOrBlank()) {
                    Quran.loadBookmarks(context)
                }

                Quran.addBookmark(ayat)

                Quran.saveBookmarks(context)
                Toast.makeText(context, "Bookmarked", Toast.LENGTH_LONG).show()
            }
        }
        return true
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