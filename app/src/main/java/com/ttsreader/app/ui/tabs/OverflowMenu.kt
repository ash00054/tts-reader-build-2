package com.ttsreader.app.ui.tabs

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** The ⋮ menu. Dark mode is switched right here. */
@Composable
fun OverflowMenu(
    darkMode: Boolean,
    onDarkMode: (Boolean) -> Unit,
    onWebPage: (() -> Unit)?,
    onCloseTab: () -> Unit,
    onSettings: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, Modifier.semantics { contentDescription = "More options" }) {
            Text("⋮", style = MaterialTheme.typography.headlineSmall)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Dark mode") },
                trailingIcon = { Switch(checked = darkMode, onCheckedChange = null) },
                onClick = { onDarkMode(!darkMode) },
            )
            DropdownMenuItem(
                text = { Text("View web page") },
                enabled = onWebPage != null,
                onClick = { open = false; onWebPage?.invoke() },
            )
            DropdownMenuItem(text = { Text("Close tab") }, onClick = { open = false; onCloseTab() })
            DropdownMenuItem(text = { Text("Settings") }, onClick = { open = false; onSettings() })
        }
    }
}
