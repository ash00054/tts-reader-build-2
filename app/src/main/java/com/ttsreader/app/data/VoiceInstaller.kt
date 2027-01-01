package com.ttsreader.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

sealed interface VoiceState {
    data object NotInstalled : VoiceState
    data class Downloading(val done: Long, val total: Long) : VoiceState
    data object Unpacking : VoiceState
    data object Installed : VoiceState
    data class Failed(val message: String) : VoiceState
}

/** requiredFiles maps a path inside the pack to the smallest size it can plausibly have. */
data class VoiceSpec(
    val name: String,
    val url: String,
    val requiredFiles: Map<String, Long>,
    val minFreeBytes: Long,
)

val BRITISH_VOICE = VoiceSpec(
    name = "kokoro-int8-multi-lang-v1_0",
    url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-int8-multi-lang-v1_0.tar.bz2",
    requiredFiles = mapOf(
        "model.int8.onnx" to 100_000_000L,
        "voices.bin" to 20_000_000L,
        "lexicon-gb-en.txt" to 1_000_000L,
        "tokens.txt" to 100L,
        "espeak-ng-data/phontab" to 1L,
    ),
    minFreeBytes = 450_000_000L,
)

/** An open download. length is -1 when the server does not say. */
class VoiceDownload(val stream: InputStream, val length: Long)

/**
 * Downloads and unpacks one voice pack. Only one run can exist at a time. Everything is built under
 * *.tmp names and the finished folder is renamed into place last, so the final folder is either
 * complete or absent.
 */
class VoiceInstaller(
    private val voicesDir: File,
    private val spec: VoiceSpec,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val open: () -> VoiceDownload,
) {
    val dir = File(voicesDir, spec.name)
    private val archive = File(voicesDir, "${spec.name}.tar.bz2.tmp")
    private val staging = File(voicesDir, "${spec.name}.tmp")
    private val lock = Any()

    private val mutableState: MutableStateFlow<VoiceState>
    val state: StateFlow<VoiceState>

    init {
        clearTemporaries() // left behind if the app was killed mid-download
        mutableState = MutableStateFlow(if (isComplete(dir)) VoiceState.Installed else VoiceState.NotInstalled)
        state = mutableState
    }

    /** Returns false, and does nothing, if a run is already going or the voice is installed. */
    fun start(): Boolean = synchronized(lock) {
        when (mutableState.value) {
            is VoiceState.Downloading, VoiceState.Unpacking, VoiceState.Installed -> false
            is VoiceState.Failed, VoiceState.NotInstalled -> {
                mutableState.value = VoiceState.Downloading(0, -1)
                scope.launch(io) { install() }
                true
            }
        }
    }

    private fun CoroutineScope.install() {
        try {
            voicesDir.mkdirs()
            clearTemporaries()
            if (voicesDir.usableSpace < spec.minFreeBytes) {
                throw IOException("Free up space first: about ${spec.minFreeBytes / 1_000_000} MB is needed")
            }
            download()
            mutableState.value = VoiceState.Unpacking
            unpack()
            val unpacked = File(staging, spec.name)
            if (!isComplete(unpacked)) throw IOException("The voice pack is missing files. Try again.")
            if (dir.exists()) dir.deleteRecursively()
            Files.move(unpacked.toPath(), dir.toPath(), StandardCopyOption.ATOMIC_MOVE)
            clearTemporaries()
            mutableState.value = VoiceState.Installed
        } catch (e: CancellationException) {
            clearTemporaries()
            mutableState.value = VoiceState.NotInstalled
            throw e
        } catch (e: Exception) {
            clearTemporaries()
            mutableState.value = VoiceState.Failed(e.message ?: "Voice download failed")
        }
    }

    private fun CoroutineScope.download() {
        val source = open()
        var done = 0L
        source.stream.use { input ->
            archive.outputStream().use { out ->
                val buffer = ByteArray(1 shl 16)
                var reported = 0L
                while (true) {
                    ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    out.write(buffer, 0, count)
                    done += count
                    if (done - reported >= 500_000) {
                        reported = done
                        mutableState.value = VoiceState.Downloading(done, source.length)
                    }
                }
            }
        }
        if (source.length >= 0 && done != source.length) {
            throw IOException("Download stopped early ($done of ${source.length} bytes). Try again.")
        }
    }

    /** Decompressing also checks the archive's built-in CRCs, so a damaged download fails here. */
    private fun CoroutineScope.unpack() {
        val root = staging.canonicalPath + File.separator
        BZip2CompressorInputStream(archive.inputStream().buffered()).use { bzip ->
            val tar = TarArchiveInputStream(bzip)
            while (true) {
                ensureActive()
                val entry = tar.nextEntry ?: break
                val out = File(staging, entry.name)
                if (!out.canonicalPath.startsWith(root)) throw IOException("Unsafe path in voice pack")
                if (entry.isDirectory) out.mkdirs()
                else if (entry.isFile) {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { tar.copyTo(it) }
                }
            }
            val rest = ByteArray(1 shl 14)
            while (bzip.read(rest) >= 0) ensureActive() // reach the final CRC
        }
    }

    private fun isComplete(folder: File) =
        spec.requiredFiles.all { (path, minSize) -> File(folder, path).let { it.isFile && it.length() >= minSize } }

    private fun clearTemporaries() {
        archive.delete()
        staging.deleteRecursively()
    }
}
