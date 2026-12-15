package com.michrohm.qqref.quran.ui

import android.os.Bundle
import android.util.Log
import android.view.ContextMenu
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import androidx.core.view.forEach
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.michrohm.qqref.R
import com.michrohm.qqref.databinding.FragmentSuratBinding
import com.michrohm.qqref.databinding.FragmentSuratBinding.inflate
import com.michrohm.qqref.quran.Ayat
import com.michrohm.qqref.quran.Quran
import com.michrohm.qqref.quran.QuranActivity
import com.michrohm.qqref.quran.QuranViewModel
import com.michrohm.qqref.quran.SuratScroll
import com.michrohm.qqref.quran.Word
import com.michrohm.qqref.quran.slm.SlmParserViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


class SuratFragment : Fragment() {
    private var _binding: FragmentSuratBinding? = null
    private var noSurat: Int = 1
    private var noKata: Int = -1
    private val vm: QuranViewModel by activityViewModels()
    private var quietSwitch = false     // true while code (not the user) sets swPerkata1
    private var isNavigatingToTarget = false

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = inflate(inflater, container, false)

        registerForContextMenu(binding.ayahsListView)
        binding.ayahsListView.setOnCreateContextMenuListener(this)
        binding.swSlm1.isSaveEnabled = false
        binding.swSlm1.isChecked = vm.isSlmEnabled
        binding.swSlm1.setOnCheckedChangeListener { _, isChecked ->
            vm.isSlmEnabled = isChecked
            if (isChecked) {
                val slmViewModel: SlmParserViewModel by viewModels()
                slmViewModel.checkModelFile()
            }
        }

        // The switch state lives in vm.suratScroll; without this Android would also restore it
        // after a view rebuild, firing the listener below on a list that is still loading.
        binding.swPerkata1.isSaveEnabled = false
        binding.swPerkata1.setOnCheckedChangeListener { _, _ ->
            if (quietSwitch) return@setOnCheckedChangeListener
            val lv = binding.ayahsListView
            if (lv.adapter == null) return@setOnCheckedChangeListener
            // Same ayah on top (row numbers do not depend on per kata), new row heights.
            displaySurat(noSurat, lv.firstVisiblePosition, 0, lv.checkedItemPosition)
        }

        binding.ayahsListView.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView, state: Int) {
                if (state == AbsListView.OnScrollListener.SCROLL_STATE_IDLE) saveScroll()
            }
            override fun onScroll(v: AbsListView, first: Int, count: Int, total: Int) {}
        })

        // Show whatever ayah was last asked for (by a tab list or a deep link). Collected for
        // as long as this view exists; when the pager rebuilds the view, it starts again with the
        // latest target. Deliberately not repeatOnLifecycle: that would redraw (and lose the
        // scroll position) every time the app comes back to the foreground.
        viewLifecycleOwner.lifecycleScope.launch {
            vm.target.collect { t ->
                val sc = vm.suratScroll?.takeIf { it.sura == t.sura }
                quietSwitch = true
                binding.swPerkata1.isChecked = t.byWord ?: sc?.byWord ?: binding.swPerkata1.isChecked
                quietSwitch = false
                noKata = t.word
                val target = rowOf(t.sura, t.ayah)
                Log.d("SuratFragment", "target sura=${t.sura}, ayah=${t.ayah}, row=$target")
                isNavigatingToTarget = true
                displaySurat(t.sura, target, 0, target)
            }
        }

        return binding.root
    }

    /** List row of an ayah: row 0 is the basmalah, except in Al-Fatihah and At-Taubah. */
    private fun rowOf(sura: Int, ayah: Int) =
        (if (sura == 1 || sura == 9) ayah - 1 else ayah).coerceAtLeast(0)

    /** Remember the scroll position (and per kata) so a rebuilt view can come back to it. */
    private fun saveScroll() {
        val b = _binding ?: return
        val lv = b.ayahsListView
        if (lv.adapter == null || isNavigatingToTarget) return
        val top = lv.getChildAt(0)?.let { it.top - lv.paddingTop } ?: 0
        vm.suratScroll = SuratScroll(noSurat, lv.firstVisiblePosition, top, b.swPerkata1.isChecked)
    }

    /** Load surah [no] and scroll so list row [row] sits [offset] px below the top. */
    private fun displaySurat(no: Int, row: Int, offset: Int, checkedRow: Int) {
        noSurat = no
        val isbw: Boolean = _binding!!.swPerkata1.isChecked
        val context = context as QuranActivity
        val ayahList = binding.ayahsListView

        if (noSurat in 1..114) {
            //val suratInfo = Quran.suratInfos!!.data[no - 1]
            val suratInfo = Quran.getSuratInfo(no - 1)
            val query = "${suratInfo.id}:1-${suratInfo.countAyat}"

            viewLifecycleOwner.lifecycleScope.launch {
                // Show loading indicator if needed
                val aList = withContext(Dispatchers.IO) { // Perform loading on a background thread
                    Quran.loadAyahsList(query, isbw)
                }

                // Update UI with loaded data
                if (!(aList[0].suraID == 1 || aList[0].suraID == 9)) {
                    // ... (Existing code for adding Basmalah)
                    val byword = Word(
                        id=0,
                        suraID = 0,
                        verseNumber = 0,
                        wordPosition =0 ,
                        wordAr = getString(R.string.basmallah),
                        rootLetters = "",
                        translateIndo = "")
                    val words: ArrayList<Word> = ArrayList()
                    words.add(byword)
                    aList.add(
                        0,
                        Ayat(
                            0,
                            0,
                            getString(R.string.basmallah),
                            0,
                            0,
                            0,
                            getString(R.string.basmallah_translate),
                            words
                        )
                    )
                }

                val ayahAdapter = AyatListAdapter(context, aList, isbw, noKata, coroutineScope=viewLifecycleOwner.lifecycleScope)
                ayahList.adapter = ayahAdapter
                ayahList.post {
                    ayahList.setSelectionFromTop(row, offset)
                    if (checkedRow >= 0) ayahList.setItemChecked(checkedRow, true)
                    vm.suratScroll = SuratScroll(no, row, offset, isbw)
                    isNavigatingToTarget = false
                }
                // Layout has not run yet, so save what was asked for rather than reading the list.
                vm.suratScroll = SuratScroll(no, row, offset, isbw)

                // Hide loading indicator if needed
            }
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

        @JvmStatic
        fun newInstance() = SuratFragment()
    }

    override fun onPause() {
        super.onPause()
        saveScroll()
    }

    override fun onDestroyView() {
        saveScroll()
        super.onDestroyView()
        _binding = null
    }

}
