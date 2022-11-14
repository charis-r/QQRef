package com.michrohm.qqtab.ui.main

import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.michrohm.qqtab.MainActivity
import com.michrohm.qqtab.Quran
import com.michrohm.qqtab.databinding.FragmentAyatBinding


class AyatFragment : Fragment() {

    private var query: String = ""
    private lateinit var etPencarian: EditText

    private var _binding: FragmentAyatBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            query = savedInstanceState.getString("QUERY_KEY", "")
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentAyatBinding.inflate(inflater, container, false)
        val root = binding.root
        val context = context as MainActivity
        Quran.loadNamaSurats(context.assets)

        etPencarian = binding.etPencarian

        binding.ayahsListView.onItemClickListener = context

        fun displayAyats(q: String) {
            try {
                val aList = Quran.loadAyahsList(context.assets, q.replace(" ", ""))
                val ayahAdapter = AyatListAdapter(context, aList)
                binding.ayahsListView.adapter = ayahAdapter
                query = q
            } catch (ex: Exception) {
                Toast.makeText(context, "Query Error. " + ex.message, Toast.LENGTH_LONG).show()
            }
        }

        binding.btnGo.setOnClickListener {
            displayAyats(etPencarian.text.toString())
        }

        etPencarian.setOnKeyListener(View.OnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_UP) {
                displayAyats(etPencarian.text.toString())
                return@OnKeyListener false
            }
            false
        })

        if (query != "") {
            //Toast.makeText(context, "Query: $query", Toast.LENGTH_LONG).show()
            displayAyats(query)
        }
        return root
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("QUERY_KEY", query)

    }


    companion object {

        private const val ARG_SECTION_NUMBER = "section_number"

        @JvmStatic
        fun newInstance(sectionNumber: Int): AyatFragment {
            return AyatFragment().apply {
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