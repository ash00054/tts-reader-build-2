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
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.horizontalScroll
import com.ttsreader.app.data.DarkStyle
import com.ttsreader.app.build.BuildInfo
import com.ttsreader.app.data.MAX_PRELOAD
import com.ttsreader.app.data.MAX_RATE
import com.ttsreader.app.data.MAX_SPEED
import com.ttsreader.app.data.MIN_RATE
import com.ttsreader.app.data.Palette
import com.ttsreader.app.data.VoiceState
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

    Scaffold(containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())
        ) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("Settings", style = MaterialTheme.typography.headlineSmall)

            Heading("Audio")
            RateSlider("Speed", settings.speed, MAX_SPEED,
                "How fast the book is read, up to 4×. Above 2× the voice may pause while it catches up.") { value -> vm.updateSettings { it.copy(speed = value) } }
            RateSlider("Pitch", settings.pitch, MAX_RATE, "Makes the voice higher or lower.") { value -> vm.updateSettings { it.copy(pitch = value) } }
            Toggle("Sound effects", "Plays a short cue for shouting and joyful lines.", settings.soundEffects) { on ->
                vm.updateSettings { it.copy(soundEffects = on) }
            }
            if (voice == VoiceState.Installed) Text("British voice installed")
            else VoiceControl(voice, vm::downloadVoice)
            Toggle("Use the phone's own voice instead", "Reads with your phone's speech engine, not the British voice.", settings.phoneVoice) { on ->
                vm.updateSettings { it.copy(phoneVoice = on) }
            }
            Text("Narrator (British voice)")
            Description("Who reads everything that is not dialogue.")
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
            Toggle("Reopen last book on start", "Opens where you left off when the app starts.", settings.resumeLast) { on ->
                vm.updateSettings { it.copy(resumeLast = on) }
            }

            Toggle("Lock earbud play/pause", "Ignores play/pause taps from Bluetooth earbuds and headset buttons. " +
                "On-screen and notification buttons still work.", settings.lockEarbudTaps) { on ->
                vm.updateSettings { it.copy(lockEarbudTaps = on) }
            }

            Heading("Chapters")
            Toggle("Force auto-next chapter", "Moves to the next chapter when this one ends.", settings.autoNext) { on ->
                vm.updateSettings { it.copy(autoNext = on) }
            }
            Toggle("Force auto-previous chapter", "Going back from the first sentence opens the end of the " +
                "previous chapter.", settings.autoPrevious) { on ->
                vm.updateSettings { it.copy(autoPrevious = on) }
            }
            Toggle("Fallback auto-open and read", "If a web chapter will not load, opens its page in the " +
                "background, follows the next or previous link and carries on reading.", settings.chapterFallback) { on ->
                vm.updateSettings { it.copy(chapterFallback = on) }
            }
            Text("Preload chapters ahead")
            Description("Webpage mode only. Keeps the next chapters ready, up to $MAX_PRELOAD, and drops each one " +
                "once read. Bigger numbers use more data.")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 5, 10, 25, MAX_PRELOAD).forEach { count ->
                    FilterChip(
                        selected = settings.preloadChapters == count,
                        onClick = { vm.updateSettings { it.copy(preloadChapters = count) } },
                        label = { Text(if (count == 0) "Off" else "$count") },
                    )
                }
            }

            Heading("Theme")
            Text("Light paper")
            Description(settings.palette.description)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Palette.entries.forEach { palette ->
                    FilterChip(
                        selected = settings.palette == palette,
                        onClick = { vm.updateSettings { it.copy(palette = palette) } },
                        label = { Text(palette.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }
            Toggle("Dark mode", "Light text on a dark background.", settings.darkMode) { on -> vm.updateSettings { it.copy(darkMode = on) } }

            Text("Dark style")
            Description("Used while dark mode is on. " + settings.darkStyle.description)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DarkStyle.entries.forEach { style ->
                    FilterChip(
                        selected = settings.darkStyle == style,
                        onClick = { vm.updateSettings { it.copy(darkStyle = style) } },
                        label = { Text(style.label) },
                    )
                }
            }

            Heading("Web page view")
            Toggle("Block ads", "Stops known ad servers in the web page view.", settings.blockAds) { on -> vm.updateSettings { it.copy(blockAds = on) } }
            Toggle("Block pop-ups", "Stops pages from opening new windows.", settings.blockPopups) { on -> vm.updateSettings { it.copy(blockPopups = on) } }
            Toggle("Load images", "Turn off to save data in the web page view.", settings.loadImages) { on -> vm.updateSettings { it.copy(loadImages = on) } }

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
private fun Toggle(label: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label)
            Description(description)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Description(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Follows the finger while dragging and saves on release. */
@Composable
private fun RateSlider(label: String, value: Float, max: Float, description: String, onSave: (Float) -> Unit) {
    var shown by remember(value) { mutableFloatStateOf(value) }
    LaunchedEffect(shown) {
        delay(150)
        if (shown != value) onSave(shown)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label ${String.format(Locale.US, "%.2f", shown)}×", Modifier.weight(1f))
        TextButton(onClick = { shown = 1f; onSave(1f) }) { Text("Reset") }
    }
    Description(description)
    Slider(
        value = shown,
        // Saved in steps of 0.05 while dragging, so speech follows the finger.
        onValueChange = { shown = ((it * 20).roundToInt() / 20f).coerceIn(MIN_RATE, max) },
        valueRange = MIN_RATE..max,
        onValueChangeFinished = { onSave(shown) },
    )
}
