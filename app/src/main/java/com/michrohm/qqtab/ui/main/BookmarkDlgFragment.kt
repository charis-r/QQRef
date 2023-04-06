package com.michrohm.qqtab.ui.main

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.fragment.app.DialogFragment
import com.michrohm.qqtab.Ayat
import com.michrohm.qqtab.MainActivity
import com.michrohm.qqtab.Quran
import com.michrohm.qqtab.R

class BookmarkDlgFragment : DialogFragment() {

    var ayatParam: String = ""
    var ket: String = ""
    private lateinit var etAyat: EditText
    private lateinit var etKet: EditText


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ayatParam = arguments?.getString(BookmarkDlgFragment.ARG_AYAT_NUMBER) ?: ""
    }
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        val context = context as MainActivity

        getDialog()!!.getWindow()?.setBackgroundDrawableResource(R.drawable.round_corner);
        val ret = inflater.inflate(R.layout.fragment_bookmark_dlg, container, false)
        etAyat =  ret.findViewById(R.id.et_ayat)
        etKet =   ret.findViewById(R.id.et_ket)

        etAyat!!.setText(ayatParam)
        etKet!!.setText("Last Read")

        val btnOk = ret.findViewById(R.id.btn_bookmark_ok) as Button
        val btnCancel = ret.findViewById(R.id.btn_bookmark_cancel) as Button
        btnOk.setOnClickListener {
            if(Quran.bookMarks.isNullOrBlank()) {
                Quran.loadBookmarks(context)
            }
            if(Quran.addBookmark(ayatParam)) {
                Quran.saveBookmarks(context)
                /*
                val tag = "android:switcher:" + R.id.view_pager + ":" + 3
                var frg = context.getSupportFragmentManager().findFragmentByTag(tag) as BookmarkFragment
                frg.displayBookmarks(context)
                 */
                Toast.makeText(context, "Bookmark ditambahkan ", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(context, "Bookmark sudah ada", Toast.LENGTH_LONG).show()
            }

            dialog?.dismiss()
        }

        btnCancel.setOnClickListener {
            dialog?.dismiss()
        }
        return  ret
    }

    override fun onStart() {
        super.onStart()
        val width = (resources.displayMetrics.widthPixels * 0.85).toInt()
        val height = (resources.displayMetrics.heightPixels * 0.40).toInt()
        dialog!!.window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    override fun onDestroyView() {
        super.onDestroyView()

    }
    companion object {

        private const val ARG_AYAT_NUMBER = ""

        @JvmStatic
        fun newInstance(ayat: Ayat): BookmarkDlgFragment {
            return BookmarkDlgFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_AYAT_NUMBER, "${ayat.suraID}:${ayat.ayaNumber}")
                }
            }
        }
    }


}