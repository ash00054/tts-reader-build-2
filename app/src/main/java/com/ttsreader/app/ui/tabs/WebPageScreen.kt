package com.ttsreader.app.ui.tabs

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.ttsreader.app.data.Settings
import com.ttsreader.app.web.BlockingWebView
import com.ttsreader.app.web.Blocking

/** The page as the site shows it, with the blockers from Settings. "Read this page" sends it to the reader. */
@Composable
fun WebPageScreen(start: String, settings: Settings, onRead: (String) -> Unit, onClose: () -> Unit) {
    var address by rememberSaveable { mutableStateOf(start) }
    var view by remember { mutableStateOf<BlockingWebView?>(null) }
    val blocking = Blocking(settings.blockAds, settings.blockPopups, settings.loadImages)
    BackHandler {
        val web = view
        if (web != null && web.canGoBack()) web.goBack() else onClose()
    }

    Scaffold { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onClose) { Text("‹ Back") }
                Text(address, Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 1,
                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                Button(onClick = { onRead(address) }) { Text("Read this page") }
            }
            AndroidView(
                factory = { context ->
                    BlockingWebView(context, onAddress = { address = it }, onCrash = onClose).also {
                        it.layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        it.applyBlocking(blocking)
                        it.loadUrl(address)
                        view = it
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                onRelease = {
                    view = null
                    it.destroy()
                },
                update = { it.applyBlocking(blocking) },
            )
        }
    }
}
