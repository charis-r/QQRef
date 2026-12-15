package com.michrohm.qqref.quran.ui

import android.os.Bundle
import android.view.ContextMenu
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.core.view.forEach
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.michrohm.qqref.R
import com.michrohm.qqref.custom.onDrawableEndClick
import com.michrohm.qqref.databinding.FragmentAyatBinding
import com.michrohm.qqref.quran.Ayat
import com.michrohm.qqref.quran.Quran
import com.michrohm.qqref.quran.QuranActivity
import com.michrohm.qqref.quran.QuranViewModel
import com.michrohm.qqref.quran.slm.SlmParserViewModel
import kotlinx.coroutines.launch


class AyatFragment : Fragment() {

    private var query: String = ""
    private val vm: QuranViewModel by activityViewModels()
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
        val context = context as QuranActivity
        try {
            Quran.loadNamaSurats()
        } catch (ex: Exception) {
            Toast.makeText(context, "Error: " + ex.message, Toast.LENGTH_LONG).show()
        }

        binding.ayahsListView2.setOnItemClickListener { parent, _, position, _ ->
            (parent.adapter.getItem(position) as? Ayat)?.let { vm.openAyah(it.suraID, it.ayaNumber) }
        }
        binding.btnGo.setOnClickListener {
            displayAyats(etPencarian.text.toString())
        }

        etPencarian = binding.etPencarian
        etPencarian.setOnKeyListener(View.OnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_UP) {
                displayAyats(etPencarian.text.toString())
                return@OnKeyListener false
            }
            false
        })

        etPencarian.onDrawableEndClick {
            etPencarian.setText("")
        }

        if (query != "") {
            //Toast.makeText(context, "Query: $query", Toast.LENGTH_LONG).show()
            displayAyats(query)
        }

        registerForContextMenu(binding.ayahsListView2)
        binding.ayahsListView2.setOnCreateContextMenuListener(this)

        binding.swSlm2.isSaveEnabled = false
        binding.swSlm2.isChecked = vm.isSlmEnabled
        binding.swSlm2.setOnCheckedChangeListener { _, isChecked ->
            vm.isSlmEnabled = isChecked
            if (isChecked) {
                val slmViewModel: SlmParserViewModel by viewModels()
                slmViewModel.checkModelFile()
            }
        }

        binding.swPerkata2.isSaveEnabled = false
        binding.swPerkata2.setOnCheckedChangeListener { _, _ ->
            val lv = binding.ayahsListView2
            val topItem = lv.firstVisiblePosition
            displayAyats(etPencarian.text.toString())
            lv.setSelection(topItem)
            lv.setItemChecked(topItem, true)
        }
        return root
    }

    fun displayAyats(q: String) {
        val b = _binding ?: return
        if (q.isBlank()) return
        val isbw: Boolean = b.swPerkata2.isChecked
        val act = activity as? QuranActivity

        if (vm.isSlmEnabled) {
            val slmViewModel: SlmParserViewModel by viewModels()
            slmViewModel.parseQuery(q) { target ->
                if (target != null) {
                    vm.openAyah(target)
                } else if (act != null && !act.isFinishing) {
                    Toast.makeText(act, "Query Error. Format query '$q' tidak valid", Toast.LENGTH_LONG).show()
                }
            }
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val sp = q.split(":")
                val nokata = if (sp.size >= 3) sp[2].toIntOrNull() ?: -1 else -1
                val aList = Quran.loadAyahsList(q.replace(" ", ""), isbw)
                val currentBinding = _binding ?: return@launch
                val ayahAdapter = AyatListAdapter(
                    requireContext(),
                    aList,
                    isbw,
                    nokata = nokata,
                    coroutineScope = viewLifecycleOwner.lifecycleScope
                )
                currentBinding.ayahsListView2.adapter = ayahAdapter
                query = q
            } catch (ex: Exception) {
                if (act != null && !act.isFinishing) {
                    Toast.makeText(act, "Query Error. " + ex.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("QUERY_KEY", query)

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
        menu.forEach { it ->
            it.setOnMenuItemClickListener { onContextItemSelected(it) }
        }
    }


    override fun onContextItemSelected(item: MenuItem): Boolean {
        val context = context as QuranActivity
        return context.processItemSelected(binding.ayahsListView2, item)
    }


    companion object {

        @JvmStatic
        fun newInstance(): AyatFragment {
            return AyatFragment().apply {
                arguments = Bundle().apply {
                    //putInt(ARG_SECTION_NUMBER, sectionNumber)
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

}
