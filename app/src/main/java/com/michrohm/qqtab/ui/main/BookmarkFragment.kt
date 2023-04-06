package com.michrohm.qqtab.ui.main

import android.app.AlertDialog
import android.os.Bundle
import android.view.*
import android.widget.AdapterView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.michrohm.qqtab.*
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

        displayBookmarks(context)

        binding.bookmarkListView.onItemClickListener = context
        binding.btnBookmarksMenu.setOnClickListener {
            val builder = AlertDialog.Builder(context)
            builder.setMessage("Anda yakin hapus semua bookmarks?")
                .setCancelable(false)
                .setPositiveButton("Ya") { dialog, id ->
                    Quran.clearBookmarks(context)
                    clearBookmarks(context)
                    Toast.makeText(context, "Bookmarks deleted.", Toast.LENGTH_LONG).show()
                }
                .setNegativeButton("Tidak") { dialog, id ->
                    dialog.dismiss()
                }
            val alert = builder.create()
            alert.show()
        }

        registerForContextMenu(binding.bookmarkListView)
        binding.bookmarkListView.setOnCreateContextMenuListener(this)

        return root
    }

    fun clearBookmarks(context: MainActivity) {
        try {
            val aList = ArrayList<Ayat>()
            val ayahAdapter = AyatListAdapter(context, aList)
            binding.bookmarkListView.adapter = ayahAdapter
        } catch (ex: Exception) {
            Toast.makeText(context, "Clear Bookmark Error. " + ex.message, Toast.LENGTH_LONG).show()
        }
    }
    fun refreshBookmark(context: MainActivity, q: String) {
        val aList = Quran.loadAyahsList(context.assets, q.replace(" ", ""))
        val ayahAdapter = AyatListAdapter(context, aList)
        binding.bookmarkListView.adapter = ayahAdapter
    }

    fun displayBookmarks(context: MainActivity) {
        //clearBookmarks(context)
        if(Quran.bookMarks.isNullOrBlank()) {
            Quran.loadBookmarks(context)
        }
        if(!Quran.bookMarks.isNullOrBlank()) {
            try {
                val aList = Quran.loadAyahsList(context.assets, Quran.bookMarks.replace(" ", ""))
                val ayahAdapter = AyatListAdapter(context, aList)
                binding.bookmarkListView.adapter = ayahAdapter
            } catch (ex: Exception) {
                //Toast.makeText(context, "Bookmark Error ${Quran.bookMarks}. " + ex.message, Toast.LENGTH_LONG).show()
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
        val context = context as MainActivity
        val inflater = context.menuInflater
        inflater.inflate(R.menu.bookmark_menu, menu)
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
            val ayatStr = "${ayat.suraID}:${ayat.ayaNumber}"
            if (item.itemId == R.id.miHapusBookmark) {
                Quran.deleteBookmark(context, ayatStr)
                displayBookmarks(context)
                Toast.makeText(context, "Bookmark ${ayatStr} deleted", Toast.LENGTH_LONG).show()
                return true
            } else if (item.itemId == R.id.miEditBookmark) {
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