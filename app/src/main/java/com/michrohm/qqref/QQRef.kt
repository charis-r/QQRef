package com.michrohm.qqref

import android.app.Application
import com.michrohm.qqref.quran.Quran

class QQRef : Application() {
    override fun onCreate() {
        super.onCreate()
        Quran.init(this)
    }
}
