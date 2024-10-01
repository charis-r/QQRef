package com.michrohm.qqref.quran.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.michrohm.qqref.custom.onDrawableEndClick
import com.michrohm.qqref.quran.QuranActivity
import com.michrohm.qqref.quran.SuratInfo
import com.michrohm.qqref.databinding.FragmentDaftarSuratBinding
import com.michrohm.qqref.quran.Quran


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
    private var lastEditedIsNama = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        noSurat = arguments?.getInt(ARG_SECTION_NUMBER) ?: 1
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentDaftarSuratBinding.inflate(inflater, container, false)
        val root = binding.root

        val context = context as QuranActivity

        Quran.loadNamaSurats(context.assets)
        val custAdapter = SurahListAdapter(context)

        val suratList = binding.simpleListView
        suratList.adapter = custAdapter
        //suratList.choiceMode = ListView.CHOICE_MODE_SINGLE
        suratList.onItemClickListener = context

        etNoSurat = binding.etNoSurat
        etNamaSurat = binding.etNamaSurat


        etNoSurat.setOnTouchListener { _, _ ->
            lastEditedIsNama = false
            false
        }
        etNoSurat.onDrawableEndClick {
            // TODO clear action
            etNoSurat.setText("")
        }

        etNamaSurat.setOnTouchListener { _, _ ->
            lastEditedIsNama = true
            false
        }

        etNamaSurat.onDrawableEndClick {
            // TODO clear action
            etNamaSurat.setText("")
        }

        fun setSelection(suratInfo: SuratInfo) {
            etNoSurat.setText(suratInfo.id.toString())
            etNamaSurat.setText(suratInfo.suratName)
            binding.simpleListView.setSelection(suratInfo.id - 1)
            binding.simpleListView.setItemChecked(suratInfo.id - 1, true)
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

        fun nomor2nama() {
            val query = etNoSurat.text.toString()
            try {
                val selectedIndex = Integer.parseInt(query) - 1
                if (selectedIndex < Quran.suratInfos!!.data.count()) {
                    val suratInfo = Quran.suratInfos!!.data[selectedIndex]
                    noSurat = suratInfo.id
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

        binding.btnNoNamaSurat.setOnClickListener {
            if (lastEditedIsNama) {
                nama2nomor()
            } else {
                nomor2nama()
            }
        }

        etNoSurat.setOnKeyListener(View.OnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_UP) {
                nomor2nama()
                return@OnKeyListener false
            }
            false
        })

        etNoSurat.setOnFocusChangeListener { view, isFocused ->
            if(view == etNoSurat && view.isFocused) {
                lastEditedIsNama = false
            }
            false
        }

        etNamaSurat.setOnKeyListener(View.OnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_UP) {
                nama2nomor()
                return@OnKeyListener false
            }
            false
        })

        etNamaSurat.setOnFocusChangeListener { view, isFocused ->
            if(view == etNamaSurat && view.isFocused) {
                lastEditedIsNama = true
            }
            false
        }


        return root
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