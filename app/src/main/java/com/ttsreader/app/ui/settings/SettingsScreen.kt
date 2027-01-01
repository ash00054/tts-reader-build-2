package com.ttsreader.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ttsreader.app.build.BuildInfo
import com.ttsreader.app.data.MAX_RATE
import com.ttsreader.app.data.MIN_RATE
import com.ttsreader.app.data.Palette
import com.ttsreader.app.data.VoiceState
import com.ttsreader.app.data.clampRate
import com.ttsreader.app.player.VoiceCast
import com.ttsreader.app.ui.ReaderViewModel
import com.ttsreader.app.ui.tabs.VoiceControl
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: ReaderViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val voice by vm.voiceState.collectAsState()

    Scaffold { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())
        ) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("Settings", style = MaterialTheme.typography.headlineSmall)

            Heading("Audio")
            Text("Speed and pitch change the voice while it is speaking.")
            RateSlider("Speed", settings.speed) { value -> vm.updateSettings { it.copy(speed = value) } }
            RateSlider("Pitch", settings.pitch) { value -> vm.updateSettings { it.copy(pitch = value) } }
            Toggle("Sound effects", settings.soundEffects) { on ->
                vm.updateSettings { it.copy(soundEffects = on) }
            }
            if (voice == VoiceState.Installed) Text("British voice installed")
            else VoiceControl(voice, vm::downloadVoice)
            Toggle("Use the phone's own voice instead", settings.phoneVoice) { on ->
                vm.updateSettings { it.copy(phoneVoice = on) }
            }
            Text("Narrator (British voice)")
            VoiceCast.voices.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (id, name) ->
                        FilterChip(
                            selected = settings.narratorVoice == id,
                            onClick = { vm.updateSettings { it.copy(narratorVoice = id) } },
                            label = { Text(name) },
                        )
                    }
                }
            }

            Heading("Reading")
            Toggle("Reopen last book on start", settings.resumeLast) { on ->
                vm.updateSettings { it.copy(resumeLast = on) }
            }

            Heading("Theme")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Palette.entries.forEach { palette ->
                    FilterChip(
                        selected = settings.palette == palette,
                        onClick = { vm.updateSettings { it.copy(palette = palette) } },
                        label = { Text(palette.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }
            Toggle("Dark mode", settings.darkMode) { on -> vm.updateSettings { it.copy(darkMode = on) } }

            Heading("Web page view")
            Toggle("Block ads", settings.blockAds) { on -> vm.updateSettings { it.copy(blockAds = on) } }
            Toggle("Block pop-ups", settings.blockPopups) { on -> vm.updateSettings { it.copy(blockPopups = on) } }
            Toggle("Load images", settings.loadImages) { on -> vm.updateSettings { it.copy(loadImages = on) } }

            Heading("About")
            Text("Version ${BuildInfo.version}")
            Text(BuildInfo.signing)
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, Modifier.padding(top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Follows the finger while dragging and saves on release. */
@Composable
private fun RateSlider(label: String, value: Float, onSave: (Float) -> Unit) {
    var shown by remember(value) { mutableFloatStateOf(value) }
    LaunchedEffect(shown) {
        delay(150)
        if (shown != value) onSave(shown)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label ${String.format(Locale.US, "%.2f", shown)}×", Modifier.weight(1f))
        TextButton(onClick = { shown = 1f; onSave(1f) }) { Text("Reset") }
    }
    Slider(
        value = shown,
        // Saved in steps of 0.05 while dragging, so speech follows the finger.
        onValueChange = { shown = clampRate((it * 20).roundToInt() / 20f) },
        valueRange = MIN_RATE..MAX_RATE,
        onValueChangeFinished = { onSave(shown) },
    )
}
