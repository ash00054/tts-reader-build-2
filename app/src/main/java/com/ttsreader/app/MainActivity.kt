package com.ttsreader.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.ttsreader.app.ui.ReaderViewModel
import com.ttsreader.app.ui.settings.SettingsScreen
import com.ttsreader.app.ui.tabs.ReaderScreen
import com.ttsreader.app.ui.tabs.WebPageScreen
import com.ttsreader.app.ui.theme.ReaderTheme

class MainActivity : ComponentActivity() {
    private val reader: ReaderViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by reader.settings.collectAsState()
            var showSettings by rememberSaveable { mutableStateOf(false) }
            var webAddress by rememberSaveable { mutableStateOf<String?>(null) }
            ReaderTheme(settings.palette, settings.darkMode, settings.darkStyle) {
                val address = webAddress
                if (showSettings) {
                    BackHandler { showSettings = false }
                    SettingsScreen(reader) { showSettings = false }
                } else if (address != null) {
                    WebPageScreen(
                        start = address,
                        settings = settings,
                        onRead = { reader.openUrl(it); webAddress = null },
                        onClose = { webAddress = null },
                    )
                } else {
                    ReaderScreen(reader, onSettings = { showSettings = true }, onWebPage = { webAddress = it })
                }
            }
        }
    }

    override fun onPause() {
        reader.savePosition()
        super.onPause()
    }

    override fun onStop() {
        reader.savePosition()
        super.onStop()
    }
}
