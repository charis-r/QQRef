package com.michrohm.qqref

import android.app.Application
import com.michrohm.qqref.quran.Quran

class QQRef : Application() {
    override fun onCreate() {
        super.onCreate()
        // Perform application-level initialization here
        Quran.init(this)
        Quran.loadSuratInfos(this)
        Quran.getSuratInfo(1)
    }

}