package com.michrohm.qqref.rootletters

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.michrohm.qqref.R
import com.michrohm.qqref.quran.Ayat
import com.michrohm.qqref.quran.Quran

class RootLettersActivity : AppCompatActivity() {
    lateinit var btnRootLettersQ:Button
    lateinit var etRootLetersQ:EditText
    lateinit var txtRootLettersHeader:TextView
    lateinit var lvRootLettersAyahs:ListView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_root_letters)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        //val context = context as RootLettersActivity
        btnRootLettersQ = findViewById<Button>(R.id.btnRootLettersQ)
        etRootLetersQ = findViewById<EditText>(R.id.etRootLetersQ)
        txtRootLettersHeader = findViewById<TextView>(R.id.txtRootLettersHeader)
         lvRootLettersAyahs = findViewById<ListView>(R.id.lvRootLettersAyahs)

        Quran.loadNamaSurats(this.assets)
        try {
            Quran.loadRootWords(this.assets)
        } catch (ex: Exception) {
            Toast.makeText(this, "Error: " + ex.message, Toast.LENGTH_LONG).show()
        }

        val qry = "ا د م"
        loadRootAyahsList(qry)

        btnRootLettersQ.setOnClickListener {
            loadRootAyahsList(etRootLetersQ.text.toString())
        }
    }

    fun loadRootAyahsList(qry: String) {
        txtRootLettersHeader.text = etRootLetersQ.text
        val aList = Quran.loadRootAyahsList(qry)
        txtRootLettersHeader.text = qry

        val adapter = RootWordListAdapter(this, aList)
        lvRootLettersAyahs.adapter = adapter
    }


}