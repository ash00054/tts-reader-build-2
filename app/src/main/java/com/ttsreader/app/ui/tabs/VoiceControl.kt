package com.ttsreader.app.ui.tabs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ttsreader.app.data.VoiceState

/** Shared by the reader and Settings. The button is disabled for as long as a run is going. */
@Composable
fun VoiceControl(state: VoiceState, onDownload: () -> Unit) {
    if (state == VoiceState.Installed) return
    val busy = state is VoiceState.Downloading || state == VoiceState.Unpacking
    Column(Modifier.fillMaxWidth()) {
        Button(onClick = onDownload, enabled = !busy) { Text("Get British voice") }
        when (state) {
            is VoiceState.Downloading -> {
                if (state.total > 0) {
                    LinearProgressIndicator(
                        progress = { (state.done.toFloat() / state.total).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Downloading ${state.done / 1_000_000} of ${state.total / 1_000_000} MB")
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Starting download")
                }
            }
            VoiceState.Unpacking -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Unpacking. This takes a few minutes on some phones; keep the app open.")
            }
            is VoiceState.Failed -> Text(state.message, color = MaterialTheme.colorScheme.error)
            VoiceState.NotInstalled, VoiceState.Installed -> Unit
        }
    }
}
