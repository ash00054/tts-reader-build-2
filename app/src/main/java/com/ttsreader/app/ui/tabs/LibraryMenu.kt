package com.ttsreader.app.ui.tabs

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import com.ttsreader.app.data.SourceKind
import com.ttsreader.app.data.TabEntity

/** The ☰ menu: the two reading modes, chapter moves and the open books. */
@Composable
fun LibraryMenu(
    mode: SourceKind,
    books: List<TabEntity>,
    activeId: Long,
    hasChapter: Boolean,
    onMode: (SourceKind) -> Unit,
    onBook: (Long) -> Unit,
    onOpenEpub: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    fun choose(action: () -> Unit) {
        open = false
        action()
    }
    Box {
        TextButton(onClick = { open = true }, Modifier.semantics { contentDescription = "Library and chapters" }) {
            Text("☰", style = MaterialTheme.typography.headlineSmall)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(SourceKind.WEB to "Webpage reading", SourceKind.EPUB to "EPUB reading").forEach { (kind, label) ->
                DropdownMenuItem(
                    text = { Text(if (kind == mode) "✓ $label" else label) },
                    onClick = { choose { onMode(kind) } },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text("« Previous chapter") }, enabled = hasChapter,
                onClick = { choose(onPrevious) })
            DropdownMenuItem(text = { Text("Next chapter »") }, enabled = hasChapter,
                onClick = { choose(onNext) })
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Open EPUB file…") }, onClick = { choose(onOpenEpub) })
            books.forEach { book ->
                DropdownMenuItem(
                    text = {
                        Text((if (book.id == activeId) "✓ " else "") + book.title, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    },
                    onClick = { choose { onBook(book.id) } },
                )
            }
        }
    }
}
