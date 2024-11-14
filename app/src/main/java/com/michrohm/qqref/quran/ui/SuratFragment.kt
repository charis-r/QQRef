package com.michrohm.qqref.quran.ui

import android.os.Bundle
import android.util.Log
import android.view.ContextMenu
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.forEach
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.michrohm.qqref.R
import com.michrohm.qqref.databinding.FragmentSuratBinding
import com.michrohm.qqref.databinding.FragmentSuratBinding.inflate
import com.michrohm.qqref.quran.Ayat
import com.michrohm.qqref.quran.Quran
import com.michrohm.qqref.quran.QuranActivity
import com.michrohm.qqref.quran.Word
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


class SuratFragment : Fragment() {
    private var _binding: FragmentSuratBinding? = null
    private var noSurat: Int = 0
    private var noAyat: Int = 0
    private var noKata: Int = 0
    private  var isByWord: Boolean = false

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        noSurat = arguments?.getInt(NO_SURAT) ?: 1
        noAyat = arguments?.getInt(NO_AYAT) ?: 1
        noKata = arguments?.getInt(NO_KATA) ?: -1
        isByWord = arguments?.getBoolean(IS_BYWORD) == true
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = inflate(inflater, container, false)

        registerForContextMenu(binding.ayahsListView)
        binding.ayahsListView.setOnCreateContextMenuListener(this)
        binding.swPerkata1.setOnCheckedChangeListener { _, _ ->
            val lv = binding.ayahsListView
            try {
                val topItem = lv.adapter.getItem(lv.firstVisiblePosition) as Ayat
                val noAyat = topItem.ayaNumber
                displaySurat(noSurat, noAyat, noKata)
            } catch (ex: Exception) {
                Log.d("msg", ex.message!!.toString())
            }
        }

        binding.swPerkata1.isChecked = isByWord

        val root = binding.root
        displaySurat(noSurat, noAyat, noKata)
        //Toast.makeText(this.context, "noKata $noKata", Toast.LENGTH_LONG).show()

        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                //displaySurat(noSurat, noAyat)
            }
        }
    }

    private fun displaySurat(no: Int, noAyat: Int, noKata: Int = -1) {
        // ... (Existing code)
        noSurat = no
        val isbw: Boolean = _binding!!.swPerkata1.isChecked
        val context = context as QuranActivity
        val ayahList = binding.ayahsListView

        if (noSurat in 1..114) {
            val suratInfo = Quran.suratInfos!!.data[no - 1]
            val query = "${suratInfo.id}:1-${suratInfo.countAyat}"

            lifecycleScope.launch {
                // Show loading indicator if needed
                val aList = withContext(Dispatchers.IO) { // Perform loading on a background thread
                    Quran.loadAyahsList(context.assets, query, isbw)
                }

                // Update UI with loaded data
                if (!(aList[0].suraID == 1 || aList[0].suraID == 9)) {
                    // ... (Existing code for adding Basmalah)
                    val byword = Word(
                        id=0,
                        suraID = 0,
                        verseNumber = 0,
                        wordPosition =0 ,
                        wordAr = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ",
                        rootLetters = "",
                        translateIndo = "")
                    val words: ArrayList<Word> = ArrayList()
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

                val ayahAdapter = AyatListAdapter(context, aList, isbw, noKata)
                ayahList.adapter = ayahAdapter
                ayahList.setSelection(noAyat)
                ayahList.setItemChecked(noAyat, true)

                // Hide loading indicator if needed
            }
        }
    }


    private fun displaySurat1(no: Int, noAyat: Int, noKata: Int = -1) {
        noSurat = no
        val isbw: Boolean = _binding!!.swPerkata1.isChecked
        val context = context as QuranActivity

        try {
            Quran.loadNamaSurats(context.assets)
        }catch (ex: Exception){
            Toast.makeText(context, "Error: " + ex.message, Toast.LENGTH_LONG).show()
        }

        val ayahList = binding.ayahsListView
        if (noSurat in 1..114) {
            val suratInfo = Quran.suratInfos!!.data[no - 1]
            val query = "${suratInfo.id}:1-${suratInfo.countAyat}"

            val aList = Quran.loadAyahsList(context.assets, query, isbw)
            if (!(aList[0].suraID == 1 || aList[0].suraID == 9)) {
                val byword = Word(
                    id=0,
                    suraID = 0,
                    verseNumber = 0,
                    wordPosition =0 ,
                    wordAr = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ",
                    rootLetters = "",
                    translateIndo = "")
                val words: ArrayList<Word> = ArrayList()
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

            val ayahAdapter = AyatListAdapter(context, aList,isbw, noKata)
            ayahList.adapter = ayahAdapter
            ayahList.setSelection(noAyat)
            ayahList.setItemChecked(noAyat, true)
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

        private const val NO_SURAT = "NO_SURAT"
        private const val NO_AYAT = "NO_AYAT"
        private const val NO_KATA = "NO_KATA"
        private const val IS_BYWORD = "IS_BYWORD"

        @JvmStatic
        fun newInstance(noSurat: Int, noAyat: Int, noKata: Int, isByWord: Boolean): SuratFragment {
            return SuratFragment().apply {
                arguments = Bundle().apply {
                    putInt(NO_SURAT, noSurat)
                    putInt(NO_AYAT, noAyat)
                    putInt(NO_KATA, noKata)
                    putBoolean(IS_BYWORD, isByWord)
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