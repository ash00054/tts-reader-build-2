package com.ttsreader.app.ui.tabs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ttsreader.app.data.TabEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabBar(
    tabs: List<TabEntity>,
    activeId: Long,
    onSelect: (Long) -> Unit,
    onClose: (Long) -> Unit,
    onNew: () -> Unit,
) {
    val list = rememberLazyListState()
    LaunchedEffect(activeId, tabs.size) {
        val index = tabs.indexOfFirst { it.id == activeId }
        if (index >= 0 && list.layoutInfo.visibleItemsInfo.none { it.index == index }) list.scrollToItem(index)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(Modifier.weight(1f), state = list, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(tabs, key = { it.id }) { tab ->
                val active = tab.id == activeId
                FilterChip(
                    selected = active,
                    onClick = { onSelect(tab.id) },
                    label = {
                        Text(tab.title, Modifier.widthIn(max = 130.dp), maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    },
                    trailingIcon = if (active && (tabs.size > 1 || tab.source.isNotEmpty())) {
                        { Text("✕", Modifier.clickable { onClose(tab.id) }.padding(horizontal = 6.dp, vertical = 4.dp)) }
                    } else null,
                )
            }
        }
        TextButton(onClick = onNew) { Text("+") }
    }
}
