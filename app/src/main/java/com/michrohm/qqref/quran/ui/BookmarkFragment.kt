package com.michrohm.qqref.quran.ui

import android.app.AlertDialog
import android.os.Bundle
import android.view.*
import android.widget.AdapterView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.michrohm.qqref.quran.QuranViewModel
import com.michrohm.qqref.*
import com.michrohm.qqref.databinding.*
import com.michrohm.qqref.quran.Bookmark
import com.michrohm.qqref.quran.Quran
import com.michrohm.qqref.quran.QuranActivity


class BookmarkFragment : Fragment() {
    private var query: String = ""

    private var _binding: FragmentBookmarkBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!
    private val vm: QuranViewModel by activityViewModels()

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
        val context = context as QuranActivity
        Quran.loadNamaSurats()

        // Draw the list now and again whenever a bookmark is added or edited (the dialogs are
        // in QuranActivity; they call vm.bookmarksChanged()).
        viewLifecycleOwner.lifecycleScope.launch {
            vm.bookmarksVersion.collect { displayBookmarks(context) }
        }

        binding.bookmarkListView.setOnItemClickListener { parent, _, position, _ ->
            (parent.adapter.getItem(position) as? Bookmark)?.let { vm.openAyah(it.ayat.suraID, it.ayat.ayaNumber) }
        }
        binding.btnBookmarksMenu.setOnClickListener {
            val builder = AlertDialog.Builder(context)
            builder.setMessage("Anda yakin hapus semua bookmarks?")
                .setCancelable(false)
                .setPositiveButton("Ya") { _, _ ->
                    Quran.clearBookmarks(context)
                    clearBookmarks(context)
                    Toast.makeText(context, "Bookmarks deleted.", Toast.LENGTH_LONG).show()
                }
                .setNegativeButton("Tidak") { dialog, _ ->
                    dialog.dismiss()
                }
            val alert = builder.create()
            alert.show()
        }

        registerForContextMenu(binding.bookmarkListView)
        binding.bookmarkListView.setOnCreateContextMenuListener(this)

        return root
    }

    private fun clearBookmarks(context: QuranActivity) {
        try {
            val bookmarkAdapter = BookmarkListAdapter(context, Quran.bookmarksList)
            binding.bookmarkListView.adapter = bookmarkAdapter
        } catch (ex: Exception) {
            Toast.makeText(context, "Clear Bookmark Error. " + ex.message, Toast.LENGTH_LONG).show()
        }
    }

    private fun displayBookmarks(context: QuranActivity) {
        //clearBookmarks(context)
        if (Quran.isBookmarksBlank()) {
            Quran.loadBookmarks(context)
        }
            try {
                val state = binding.bookmarkListView.onSaveInstanceState()
                val bookmarkAdapter = BookmarkListAdapter(context, Quran.bookmarksList)
                binding.bookmarkListView.adapter = bookmarkAdapter
                if(state !=null){
                    binding.bookmarkListView.onRestoreInstanceState(state)
                }
            } catch (ex: Exception) {
                println(ex.message)
                //Toast.makeText(context, "Bookmark Error ${Quran.bookMarks}. " + ex.message, Toast.LENGTH_LONG).show()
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
        inflater.inflate(R.menu.bookmark_menu, menu)
    }


    override fun onContextItemSelected(item: MenuItem): Boolean {
        val context = context as QuranActivity
        val listView = binding.bookmarkListView
        try {
            val menuinfo = item.menuInfo as AdapterView.AdapterContextMenuInfo
            val selectpos = menuinfo.position //position in the adapter
            val bm = listView.getItemAtPosition(selectpos) as Bookmark
            val ayat = bm.ayat
            val ayatStr = "${ayat.suraID}:${ayat.ayaNumber}"
            if (item.itemId == R.id.miHapusBookmark) {
                Quran.deleteBookmark(context, ayat)
                clearBookmarks(context)
                displayBookmarks(context)
                Toast.makeText(context, "Bookmark $ayatStr deleted", Toast.LENGTH_LONG).show()
                return true
            } else if (item.itemId == R.id.miEditBookmark) {
                context.showEditBookmarkDlg(bm)
                return true
            }
        } catch(ex: Exception) {
            Toast.makeText(context, "Error ${ex.message}", Toast.LENGTH_LONG).show()
        }
        return false
    }

    companion object {

        @JvmStatic
        fun newInstance(): BookmarkFragment {
            return BookmarkFragment().apply {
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
