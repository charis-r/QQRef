package com.michrohm.qqtab.ui.main

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.viewpager.widget.ViewPager
import com.michrohm.qqtab.*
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

        binding.ayahsListView2.onItemClickListener = context
        fun displayAyats(q: String) {
            try {
                val aList = Quran.loadAyahsList(context.assets, q.replace(" ", ""))
                val ayahAdapter = AyatListAdapter(context, aList)
                binding.ayahsListView2.adapter = ayahAdapter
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
        registerForContextMenu(binding.ayahsListView2)
        binding.ayahsListView2.setOnCreateContextMenuListener(this)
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
        val listView = binding.ayahsListView2
        val menuinfo = item.menuInfo as AdapterView.AdapterContextMenuInfo
        val selectpos = menuinfo.position //position in the adapter
        val obj = listView.getItemAtPosition(selectpos)
        var ayat: Ayat? = null
        if (obj is Ayat) {
            ayat = obj
        }
        if (ayat != null) {
        val ayatStr = "${ayat.suraID}:${ayat.ayaNumber}"

            if (item.itemId == R.id.miCopy) {
                val txt = "${ayat.ayaText}\r\n" +
                        "${ayat.translationAyaText}\r\n" +
                        "(${Quran.getNamaSurat(ayat.suraID)} ${ayat.suraID}:${ayat.ayaNumber})"
                val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clipData = ClipData.newPlainText("text", txt)
                clipboardManager.setPrimaryClip(clipData)
                Toast.makeText(context, "text copied to clipboard", Toast.LENGTH_LONG).show()
                return true
            } else if (item.itemId == R.id.miBookmark) {
                showBookmarkDlg(ayatStr,context)
                return true
            }
        }
        return false
    }

    fun refreshBookmark(){
        val context = context as MainActivity
        val tag = "android:switcher:" + R.id.view_pager + ":" + 3
        val fm = context.getSupportFragmentManager()
        var bookmarkFragment: BookmarkFragment? = fm.findFragmentByTag(tag) as BookmarkFragment

        if (bookmarkFragment != null) {
            bookmarkFragment.displayBookmarks(context)
            //Toast.makeText(context, Quran.bookMarks, Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(context, "bookmarkFragment = null", Toast.LENGTH_LONG).show()
        }
    }

    fun showBookmarkDlg(ayatStr: String, context: MainActivity) {
        val builder = AlertDialog.Builder(context)
        val inflater = layoutInflater
        builder.setTitle("Bookmark")
        val dialogLayout = inflater.inflate(R.layout.dialog_bookmark, null)
        val ayatText = dialogLayout.findViewById<TextView>(R.id.tvAyatBookmark)
        ayatText.setText(ayatStr)
        val editText  = dialogLayout.findViewById<EditText>(R.id.etBookmarkDesc)

        builder.setView(dialogLayout)
        builder.setPositiveButton("OK") { dialogInterface, i ->
            if(Quran.bookMarks.isNullOrBlank()) {
                Quran.loadBookmarks(context)
            }
            if(Quran.addBookmark(ayatStr)) {
                Quran.saveBookmarks(context)
                Toast.makeText(context, "Bookmark ditambahkan ", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(context, "Bookmark sudah ada", Toast.LENGTH_LONG).show()
            }
            context.jumpToBookmark()
            refreshBookmark()
        }
        builder.show()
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