package com.michrohm.qqtab.ui.main

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.View.OnTouchListener
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment
import com.michrohm.qqtab.MainActivity
import com.michrohm.qqtab.Quran
import com.michrohm.qqtab.SuratInfo
import com.michrohm.qqtab.databinding.FragmentDaftarSuratBinding


/**
 * A placeholder fragment containing a simple view.
 */
class DaftarSuratFragment : Fragment() {

    private var _binding: FragmentDaftarSuratBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    private var noSurat: Int = 0
    private lateinit var etNoSurat: EditText
    private lateinit var etNamaSurat: EditText
    private var evalue: String = "NO"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        noSurat = arguments?.getInt(ARG_SECTION_NUMBER) ?: 1
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {

        _binding = FragmentDaftarSuratBinding.inflate(inflater, container, false)
        val root = binding.root

        val context = context as MainActivity

        Quran.loadNamaSurats(context.assets)
        val custAdapter = SurahListAdapter(context, Quran.quran)

        val suratList = binding!!.simpleListView
        suratList.setAdapter(custAdapter)
        //suratList.choiceMode = ListView.CHOICE_MODE_SINGLE
        suratList.onItemClickListener = context

        etNoSurat = binding!!.etNoSurat
        etNamaSurat = binding!!.etNamaSurat

        binding!!.btnNmSurat.setOnClickListener {
            val query = etNoSurat.text.toString()
            try {
                val selectedIndex = Integer.parseInt(query) - 1
                Toast.makeText(
                    context, "selectedIndex $selectedIndex",
                    Toast.LENGTH_LONG
                ).show()
                if (selectedIndex < Quran.quran.suratInfos!!.data.count()) {
                    val suratInfo = Quran.quran.suratInfos!!.data[selectedIndex]
                    setSelection(suratInfo)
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
            val suratInfo = Quran.getMostSimilar(namaSurat)

            if (suratInfo != null) {
                setSelection(suratInfo)
            } else {
                etNoSurat.setText("")
                Toast.makeText(
                    context,
                    "Query Error nama surat $namaSurat tidak ditemukan",
                    Toast.LENGTH_LONG
                ).show()
            }

        }
/*
        etNoSurat.setOnTouchListener { arg0, arg1 ->
            evalue = "NO"
            false
        }

        etNamaSurat.setOnTouchListener { arg0, arg1 ->
            evalue = "NAMA"
            false
        }

        binding!!.btnNoNamaSurat.setOnClickListener {
            if (evalue == "NO") {
                nomor2nama()
            } else {
                nama2nomor()
            }
            if (noSurat > 0 && noSurat <= 114) {
                val suratInfo = Quran.quran.suratInfos!!.data[noSurat]
                setSelection(suratInfo)
            }
        }

 */

        return root
    }

    fun nomor2nama() {
        val query = etNoSurat.text.toString()
        try {
            val selectedIndex = Integer.parseInt(query) - 1
            if (selectedIndex < Quran.quran.suratInfos!!.data.count()) {
                val suratInfo = Quran.quran.suratInfos!!.data[selectedIndex]
                noSurat = selectedIndex +1
                //setSelection(suratInfo)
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

    fun nama2nomor() {
        val namaSurat = etNamaSurat.text.toString()
        val suratInfo = Quran.getMostSimilar(namaSurat)

        if (suratInfo != null) {
            setSelection(suratInfo)
            noSurat = suratInfo.id
        } else {
            etNoSurat.setText("")
            Toast.makeText(
                context,
                "Query Error nama surat $namaSurat tidak ditemukan",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun setSelection(suratInfo: SuratInfo) {
        etNoSurat.setText(suratInfo.id.toString())
        etNamaSurat.setText(suratInfo.suratName)
        binding.simpleListView.setSelection(suratInfo.id - 1)
        binding.simpleListView.setItemChecked(suratInfo.id - 1, true)
    }

    companion object {

        private const val ARG_SECTION_NUMBER = "section_number"

        @JvmStatic
        fun newInstance(noSurat: Int): DaftarSuratFragment {
            return DaftarSuratFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_SECTION_NUMBER, noSurat)
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

}