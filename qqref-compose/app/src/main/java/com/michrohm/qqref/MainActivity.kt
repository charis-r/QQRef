package com.michrohm.qqref

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.michrohm.qqref.ui.MainScreen
import com.michrohm.qqref.ui.theme.QQRefTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            QQRefTheme {
                MainScreen()
            }
        }
    }
}
