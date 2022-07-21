package com.michrohm.qqtab.ui.main

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.michrohm.qqtab.Ayat
import com.michrohm.qqtab.MainActivity
import com.michrohm.qqtab.Quran
import com.michrohm.qqtab.databinding.FragmentAyatBinding
import com.michrohm.qqtab.databinding.FragmentSuratBinding
import kotlinx.coroutines.flow.merge
import java.util.ArrayList


// TODO: Rename parameter arguments, choose names that match
// the fragment initialization parameters, e.g. ARG_ITEM_NUMBER
private const val ARG_PARAM1 = "param1"
private const val ARG_PARAM2 = "param2"

/**
 * A simple [Fragment] subclass.
 * Use the [AyatFragment.newInstance] factory method to
 * create an instance of this fragment.
 */
class SuratFragment : Fragment() {
    private var _binding: FragmentSuratBinding? = null
    private var noSurat: Int = 0
    //var context: MainActivity? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        noSurat = arguments?.getInt(SuratFragment.ARG_SECTION_NUMBER) ?: 1
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {

        _binding = FragmentSuratBinding.inflate(inflater, container, false)
        val root = binding.root
        val context = context as MainActivity
        Quran.loadNamaSurats(context!!.assets)

        val ayahList = binding.ayahsListView
        if(noSurat >0 && noSurat <=114) {
            val suratInfo = Quran.quran.suratInfos!!.data[noSurat -1]
            val query = "${suratInfo.id}:1-${suratInfo.countAyat}"

            val aList = Quran.loadAyahsList(context!!.assets, query)
            if(!(aList[0].suraID == 1 || aList[0].suraID == 9 )) {
                val b = Ayat(
                    0, 0, "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ",
                    0, 0, 0,
                    "Dengan nama Allah Yang Maha Pengasih lagi Maha Penyayang."
                )
                aList.add(0, b)
            }

            val ayahAdapter = AyatListAdapter(context!!, aList)
            ayahList.adapter = ayahAdapter
        }

        return root
    }


    fun displaySurat(no:Int){
        noSurat = no
        val context = context as MainActivity
        Quran.loadNamaSurats(context!!.assets)

        val ayahList = binding.ayahsListView
        if(noSurat >0 && noSurat <=114) {
            val suratInfo = Quran.quran.suratInfos!!.data[noSurat -1]
            val query = "${suratInfo.id}:1-${suratInfo.countAyat}"

            val aList = Quran.loadAyahsList(context!!.assets, query)
            if(!(aList[0].suraID == 1 || aList[0].suraID == 9 )) {
                val b = Ayat(
                    0, 0, "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ",
                    0, 0, 0,
                    "Dengan nama Allah Yang Maha Pengasih lagi Maha Penyayang."
                )
                aList.add(0, b)
            }

            val ayahAdapter = AyatListAdapter(context!!, aList)
            ayahList.adapter = ayahAdapter
        }
    }

    companion object {
        /**
         * The fragment argument representing the section number for this
         * fragment.
         */
        private const val ARG_SECTION_NUMBER = "section_number"

        /**
         * Returns a new instance of this fragment for the given section
         * number.
         */
        @JvmStatic
        fun newInstance(sectionNumber: Int): SuratFragment {
            return SuratFragment().apply {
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

    fun gotoSurat(position: Int) {
        Toast.makeText(context, "Pilih surat $position", Toast.LENGTH_LONG).show()
        displaySurat(position + 1)
    }
}