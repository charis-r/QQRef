package com.michrohm.qqtab.ui.main

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.*
import android.widget.AdapterView
import android.widget.EditText
import android.widget.ListView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.michrohm.qqtab.*
import com.michrohm.qqtab.databinding.FragmentAyatBinding
import com.michrohm.qqtab.databinding.FragmentBookmarkBinding
import java.util.ArrayList


class BookmarkFragment : Fragment() {
    private var query: String = ""

    private var _binding: FragmentBookmarkBinding? = null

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

        _binding = FragmentBookmarkBinding.inflate(inflater, container, false)
        val root = binding.root
        val context = context as MainActivity
        Quran.loadNamaSurats(context.assets)

        fun displayAyats(q: String) {
            try {
                val aList = Quran.loadAyahsList(context.assets, q.replace(" ", ""))
                val ayahAdapter = AyatListAdapter(context, aList)
                binding.bookmarkListView.adapter = ayahAdapter
            } catch (ex: Exception) {
                Toast.makeText(context, "Bookmark Error. " + ex.message, Toast.LENGTH_LONG).show()
            }
        }
        if(Quran.bookMarks.isNullOrBlank()) {
            Quran.loadBookmarks(context)
        }
        if(!Quran.bookMarks.isNullOrBlank()) {
            displayAyats(Quran.bookMarks)
        }
        binding.bookmarkListView.onItemClickListener = context

        return root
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
        val context = context as MainActivity
        val inflater = context.menuInflater
        inflater.inflate(R.menu.ayat_menu, menu)
    }


    override fun onContextItemSelected(item: MenuItem): Boolean {
        val context = context as MainActivity
        val listView = binding.bookmarkListView
        val menuinfo = item.menuInfo as AdapterView.AdapterContextMenuInfo
        val selectpos = menuinfo.position //position in the adapter
        val obj = listView.getItemAtPosition(selectpos)
        var ayat: Ayat? = null
        if (obj is Ayat && obj !=null) {
            ayat = obj
            if (item.title == "Copy") {
                val txt = "${ayat.ayaText}\r\n" +
                        "${ayat.translationAyaText}\r\n" +
                        "(${Quran.getNamaSurat(ayat.suraID)} ${ayat.suraID}:${ayat.ayaNumber})"
                val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clipData = ClipData.newPlainText("text", txt)
                clipboardManager.setPrimaryClip(clipData)
                Toast.makeText(context, "text copied to clipboard", Toast.LENGTH_LONG).show()
                return true
            } else if (item.title === "Bookmarks") {
                return true
            }
        }

        return false
    }

    companion object {

        private const val ARG_SECTION_NUMBER = "section_number"

        @JvmStatic
        fun newInstance(sectionNumber: Int): BookmarkFragment {
            return BookmarkFragment().apply {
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