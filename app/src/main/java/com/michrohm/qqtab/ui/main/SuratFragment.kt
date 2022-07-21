package com.michrohm.qqtab.ui.main

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.michrohm.qqtab.MainActivity
import com.michrohm.qqtab.Quran
import com.michrohm.qqtab.databinding.FragmentSuratBinding

/**
 * A placeholder fragment containing a simple view.
 */
class SuratFragment : Fragment() {

    private lateinit var pageViewModel: PageViewModel
    private var _binding: FragmentSuratBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pageViewModel = ViewModelProvider(this).get(PageViewModel::class.java).apply {
            setIndex(arguments?.getInt(ARG_SECTION_NUMBER) ?: 1)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {

        _binding = FragmentSuratBinding.inflate(inflater, container, false)
        val root = binding.root

        val context = context as MainActivity

        Quran.loadNamaSurats(context.assets)
        val custAdapter = SurahListAdapter(context, Quran.quran)

        val suratList = binding!!.simpleListView
        suratList.setAdapter(custAdapter)

        val etNoSurat = binding!!.etNoSurat
        val etNamaSurat = binding!!.etNamaSurat

        binding!!.btnNmSurat.setOnClickListener {
            val query = etNoSurat.text.toString()
            try {
                val selectedIndex = Integer.parseInt(query) - 1
                if (selectedIndex < Quran.quran.suratInfos!!.data.count()) {
                    etNamaSurat.setText(Quran.quran.suratInfos!!.data[selectedIndex].suratName)
                    suratList.setSelection(selectedIndex)
                    suratList.setItemChecked(selectedIndex, true)
                } else
                    Toast.makeText(
                        context, "Query Error nomor surat $query. Nomor surat harus antara 1- 114",
                        Toast.LENGTH_LONG
                    ).show()
            } catch (ex: Exception) {
                Toast.makeText(
                    context, "Query Error. ${ex.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        binding.btnNoSurat.setOnClickListener {
            val namaSurat = etNamaSurat.text.toString()
            val surahInfo = Quran.getMostSimilar(namaSurat)

            if (surahInfo != null) {
                etNoSurat.setText(surahInfo.id.toString())
                etNamaSurat.setText(surahInfo.suratName)
                binding.simpleListView.setSelection(surahInfo.id - 1)
                binding.simpleListView.setItemChecked(surahInfo.id - 1, true)
            } else {
                etNoSurat.setText("")
                Toast.makeText(
                    context,
                    "Query Error nama surat $namaSurat tidak ditemukan",
                    Toast.LENGTH_LONG
                ).show()
            }

        }

        return root
    }

    companion object {
        /**
         * The fragment argument representing the section number for this
         * fragment.
         */
        private const val ARG_SECTION_NUMBER = "section_number"

        /**
         * Returns a new instance of this fragment for the given section
         * number.
         */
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
}