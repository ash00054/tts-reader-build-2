package com.ttsreader.app.data

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** Copies a picked EPUB into app storage. The name comes from the contents, so one book keeps one place. */
fun importEpub(input: InputStream, booksDir: File): File {
    booksDir.mkdirs()
    val temporary = File.createTempFile("import", ".tmp", booksDir)
    try {
        val digest = MessageDigest.getInstance("SHA-256")
        temporary.outputStream().use { out ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
                out.write(buffer, 0, count)
            }
        }
        val name = digest.digest().take(12).joinToString("") { "%02x".format(it) }
        val target = File(booksDir, "$name.epub")
        if (!target.exists() && !temporary.renameTo(target)) error("Could not store the book")
        return target
    } finally {
        temporary.delete()
    }
}
