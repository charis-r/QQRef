package com.michrohm.qqref

import android.content.Intent
import android.location.Geocoder
import android.os.Bundle
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import com.michrohm.qqref.asmaulhusna.AsmaActivity
import com.michrohm.qqref.quran.QuranActivity
import com.michrohm.qqref.databinding.ActivityMenuBinding
import java.io.IOException
import java.util.GregorianCalendar
import java.util.Locale
import com.michrohm.azan.Azan
import com.michrohm.azan.Method
import com.michrohm.azan.astrologicalCalc.Location
import com.michrohm.azan.astrologicalCalc.SimpleDate
import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.text.Spannable
import android.text.SpannableString
import android.text.style.TabStopSpan
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.graphics.set
import com.michrohm.qqref.rootletters.RootLettersActivity
import java.util.Calendar


class MenuActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMenuBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_menu)
        binding = ActivityMenuBinding.inflate(layoutInflater)
        binding.btnQqref.setOnClickListener {
            val intent = Intent(this, QuranActivity::class.java)
            intent.putExtra("key", "")
            startActivity(intent)
        }

        binding.btnAsma.setOnClickListener {
            val intent = Intent(this, AsmaActivity::class.java)
            intent.putExtra("key", "")
            startActivity(intent)
        }

        binding.btnRoot.setOnClickListener {
            val intent = Intent(this, RootLettersActivity::class.java)
            intent.putExtra("qry", "ر ح م")
            startActivity(intent)
        }

        Thread.setDefaultUncaughtExceptionHandler(CrashHandler())
        setContentView(binding.root)

//        val txtInfo = findViewById<TextView>(R.id.txtInfo)

//        val LOCATION_PERMISSION_REQUEST_CODE = 10
//        ActivityCompat.requestPermissions(
//            this,
//            arrayOf(
//                Manifest.permission.ACCESS_FINE_LOCATION,
//                Manifest.permission.ACCESS_COARSE_LOCATION
//            ),
//            LOCATION_PERMISSION_REQUEST_CODE
//        )
//
//        val fusedLocationClient =
//            com.google.android.gms.location.LocationServices
//                .getFusedLocationProviderClient(this)
//
//        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
//            if (ActivityCompat.checkSelfPermission(
//                    this,
//                    Manifest.permission.ACCESS_FINE_LOCATION
//                ) != PackageManager.PERMISSION_GRANTED &&
//                ActivityCompat.checkSelfPermission(
//                    this,
//                    Manifest.permission.ACCESS_COARSE_LOCATION
//                ) != PackageManager.PERMISSION_GRANTED
//            ) {
//                txtInfo.text = azan(-6.874582561695224, 107.63819846669999)
//                return
//            }
//
//            fusedLocationClient.lastLocation
//                .addOnSuccessListener { location: android.location.Location? ->
//                    // Got last known location. In some rare situations this can be null.
//                    if (location != null) {
//                        val latitude = location.latitude
//                        val longitude = location.longitude
//                        txtInfo.text = azan(latitude, longitude)
//                    } else {
//
//                        val text = azan(-6.874582561695224, 107.63819846669999)
//                        val spannable = SpannableString(text)
//                        val tabStops = intArrayOf(800) // Pixel positions for tab stops
//
//                        for (i in tabStops.indices) {
//                            spannable.setSpan(
//                                TabStopSpan.Standard(tabStops[i]), 0,
//                                text.length,
//                                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
//                            )
//                        }
//                        txtInfo.text = text
//
//                        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
//                        val intent = Intent(this, MenuActivity::class.java)
//                        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
//                        val calendar = android.icu.util.Calendar.getInstance()
//                        calendar.set(Calendar.HOUR_OF_DAY, 21) // Set hour to 10 AM
//                        calendar.set(Calendar.MINUTE, 12)     // Set minute to 30
//                        calendar.set(Calendar.SECOND, 0)      // Set seconds to 0
//
//                        alarmManager.setExactAndAllowWhileIdle(
//                            AlarmManager.RTC_WAKEUP,
//                            calendar.timeInMillis,
//                            pendingIntent
//                        )
//                    }
//                }
//        } else {
//            TODO("VERSION.SDK_INT < M")
//        }
//    }
    }

    fun azan(latitude: Double, longitude: Double): String {
        var gc = Geocoder(this, Locale.getDefault())
        try {
            val addresses =
                gc.getFromLocation(latitude, longitude, 1) // San Francisco coordinates
            if (addresses!!.isNotEmpty()) {
                val cityName = addresses.get(0).locality
                Log.d("LocationName", "City: $cityName") // Output: City: San Francisco
            }
        } catch (e: IOException) {
            Log.e("LocationName", "Geocoding error: ${e.message}")
        }
        val today = SimpleDate(GregorianCalendar())
        val location = Location(latitude, longitude, 7.0, 0)
        val azan = Azan(location, Method.CH_EGYPT_SURVEY)
        val prayerTimes = azan.getPrayerTimes(today)
        val imsaak = azan.getImsaak(today)
        val sb = StringBuilder()

        val geocoder = Geocoder(this, Locale.getDefault())
        try {
            val addresses =
                geocoder.getFromLocation(latitude, longitude, 1) // San Francisco coordinates
            if (addresses!!.isNotEmpty()) {
                val cityName = addresses.get(0).locality
                sb.appendLine("Location: $cityName") // Output: City: San Francisco
            }
        } catch (e: IOException) {
            sb.appendLine("LocationName. Geocoding error: ${e.message}")
        }
        sb.appendLine("imsaak ${getString(R.string.tab)} $imsaak")
        sb.appendLine("Subuh ${getString(R.string.tab)} ${prayerTimes.fajr()}")
        sb.appendLine("Syruq ${getString(R.string.tab)} ${prayerTimes.shuruq()}")
        sb.appendLine("Dzuhr ${getString(R.string.tab)} ${prayerTimes.thuhr()}")
        sb.appendLine("Ashar ${getString(R.string.tab)} ${prayerTimes.assr()}")
        sb.appendLine("Maghrib ${getString(R.string.tab)} ${prayerTimes.maghrib()}")
        sb.appendLine("Isya ${getString(R.string.tab)} ${prayerTimes.ishaa()}")
        return sb.toString()
    }
}

