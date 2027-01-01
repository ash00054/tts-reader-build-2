package com.ttsreader.app.ui.tabs

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ttsreader.app.data.SourceKind
import com.ttsreader.app.data.Tabs
import androidx.compose.ui.graphics.Color
import com.ttsreader.app.reader.Chunk
import com.ttsreader.app.web.UrlNormalizer
import com.ttsreader.app.ui.ReaderViewModel

@Composable
fun ReaderScreen(vm: ReaderViewModel, onSettings: () -> Unit, onWebPage: (String) -> Unit) {
    val state by vm.state.collectAsState()
    val voice by vm.voiceState.collectAsState()
    val settings by vm.settings.collectAsState()
    val activeTab = state.tabs.firstOrNull { it.id == state.activeId }
    var address by rememberSaveable(state.activeId, activeTab?.source) {
        mutableStateOf(activeTab?.takeIf { it.kind == SourceKind.WEB.name }?.source.orEmpty())
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.openEpub(uri)
    }
    val current = state.chunks.getOrNull(state.current)
    val mode = activeTab?.let(Tabs::mode) ?: SourceKind.WEB
    val web = mode == SourceKind.WEB
    val modeTabs = state.tabs.filter { Tabs.mode(it) == mode }
    val preloadReady by vm.preloadReady.collectAsState()
    val openEpub = { picker.launch(arrayOf("application/epub+zip")) }
    val playback by vm.playback.collectAsState()
    val context = LocalContext.current
    // Reading works even if notifications are refused; only the controls are hidden then.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.play() }
    val play: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else vm.play()
    }

    // Each tab, book and chapter has its own scroll place.
    val tabId = state.tab?.id
    val list = remember(tabId, state.tab?.source, state.chapter) {
        // While speech is running the spoken sentence matters more than where the page was left.
        val saved = if (playback.playing) null else tabId?.let(vm::scrollOf)
        LazyListState(saved?.first ?: current?.paragraph ?: 0, saved?.second ?: 0)
    }
    val followed = remember(list) { mutableStateOf(current?.paragraph) }
    LaunchedEffect(list, current?.paragraph) {
        val paragraph = current?.paragraph ?: return@LaunchedEffect
        if (paragraph == followed.value) return@LaunchedEffect // keep the place the reader scrolled to
        followed.value = paragraph
        if (list.layoutInfo.visibleItemsInfo.none { it.index == paragraph }) list.scrollToItem(paragraph)
    }
    LaunchedEffect(list) {
        if (tabId == null) return@LaunchedEffect
        snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }
            .collect { vm.rememberScroll(tabId, it.first, it.second) }
    }
    val webPage = UrlNormalizer.normalize(address)

    Scaffold(
        containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 12.dp)) {
                if (current != null) {
                    val speaking = if (playback.playing) {
                        if (playback.preparing) " · preparing" else " · ${playback.label}"
                    } else ""
                    Text("Sentence ${state.current + 1} of ${state.chunks.size}$speaking",
                        style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                playback.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Button(onClick = if (playback.playing) vm::pause else play, enabled = current != null) {
                        Text(if (playback.playing) "Pause" else "Play")
                    }
                    TextButton(onClick = vm::stop, enabled = playback.active) { Text("Stop") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = vm::previousChapter) { Text("« Chapter") }
                    TextButton(onClick = { vm.step(-1) }) { Text("‹ Back") }
                    TextButton(onClick = { vm.step(1) }) { Text("Next ›") }
                    TextButton(onClick = vm::nextChapter) { Text("Chapter »") }
                }
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 16.dp).fillMaxSize()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LibraryMenu(
                    mode = mode,
                    books = state.tabs.filter { Tabs.mode(it) == SourceKind.EPUB && it.source.isNotEmpty() },
                    activeId = state.activeId,
                    hasChapter = state.book != null && !state.loading,
                    onMode = vm::switchMode,
                    onBook = { vm.switchMode(SourceKind.EPUB); vm.selectTab(it) },
                    onOpenEpub = openEpub,
                    onPrevious = vm::previousChapter,
                    onNext = vm::nextChapter,
                )
                Text(if (web) "Web reader" else "EPUB reader", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    fontFamily = FontFamily.Serif)
                OverflowMenu(
                    darkMode = settings.darkMode,
                    onDarkMode = { on -> vm.updateSettings { it.copy(darkMode = on) } },
                    onWebPage = webPage?.takeIf { web }?.let { url -> { onWebPage(url) } },
                    onCloseTab = { vm.closeTab(state.activeId) },
                    onSettings = onSettings,
                )
            }
            TabBar(modeTabs, state.activeId, vm::selectTab, vm::closeTab, vm::newTab)
            if (web) OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(),
                label = { Text("Chapter web address") }, singleLine = true)
            Row {
                if (web) {
                    TextButton(onClick = { vm.openUrl(address) }, enabled = address.isNotBlank()) { Text("Open page") }
                    TextButton(onClick = { webPage?.let(onWebPage) }, enabled = webPage != null) { Text("View page") }
                } else {
                    TextButton(onClick = openEpub) { Text("Open EPUB") }
                }
            }
            if (web && settings.preloadChapters > 0 && state.book != null) {
                Text("$preloadReady of ${settings.preloadChapters} chapters preloaded",
                    style = MaterialTheme.typography.labelSmall)
            }
            VoiceControl(voice, vm::downloadVoice)
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = vm::retryLast) { Text("Try again") }
            }
            val chapter = state.book?.chapters?.getOrNull(state.chapter)
            if (chapter == null) {
                if (!state.loading) Text(if (web) "Paste a chapter address to start reading." else "Open an EPUB to start reading.")
            } else {
                Text(chapter.title, style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Serif)
            }
            LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(state.paragraphs) { index, paragraph ->
                    Paragraph(index, paragraph, state.chunks, current, vm::select)
                }
            }
        }
    }
}

/** One paragraph with the current sentence marked. Tapping a sentence moves there. */
@Composable
private fun Paragraph(index: Int, text: String, chunks: List<Chunk>, current: Chunk?, onSelect: (Int) -> Unit) {
    val own = remember(chunks, index) { chunks.withIndex().filter { it.value.paragraph == index } }
    // Offset of this paragraph in the chapter: its first chunk's start, less that chunk's position in it.
    val base = remember(own, text) { own.firstOrNull()?.let { it.value.start - text.indexOf(it.value.text) } ?: 0 }
    val layout = remember { mutableStateOf<TextLayoutResult?>(null) }
    val select by rememberUpdatedState(onSelect)
    val mark = MaterialTheme.colorScheme.secondaryContainer

    val styled = buildAnnotatedString {
        append(text)
        if (current?.paragraph == index) {
            addStyle(SpanStyle(background = mark),
                (current.start - base).coerceIn(0, text.length), (current.end - base).coerceIn(0, text.length))
        }
    }
    Text(
        styled,
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .pointerInput(own, base) {
                detectTapGestures { point ->
                    val offset = base + (layout.value?.getOffsetForPosition(point) ?: return@detectTapGestures)
                    own.lastOrNull { it.value.start <= offset }?.let { select(it.index) }
                }
            },
        fontFamily = FontFamily.Serif,
        fontSize = 18.sp,
        lineHeight = 28.sp,
        onTextLayout = { layout.value = it },
    )
}
