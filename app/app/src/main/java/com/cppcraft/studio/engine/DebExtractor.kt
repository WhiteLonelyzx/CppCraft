package com.cppcraft.studio.engine

import android.system.Os
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import org.tukaani.xz.XZInputStream

/**
 * Minimal Debian package (.deb) extractor: parses the `ar` container, decompresses
 * data.tar.xz with the pure-Java XZ library and unpacks the POSIX tar payload,
 * restoring permission bits and symbolic links.
 *
 * Termux packages are built for the prefix `/data/data/com.termux/files/usr`; the
 * payload paths are rebased onto [destDir] so the toolchain can live anywhere.
 */
object DebExtractor {

    private const val TERMUX_PREFIX = "data/data/com.termux/files/usr"
    private const val TERMUX_ABS = "/data/data/com.termux/files/usr"

    fun extract(debFile: File, destDir: File) {
        java.io.RandomAccessFile(debFile, "r").use { raf ->
            val magic = ByteArray(8)
            raf.readFully(magic)
            if (String(magic, Charsets.US_ASCII) != "!<arch>\n") {
                throw IOException("不是有效的 deb 包: ${debFile.name}")
            }
            val header = ByteArray(60)
            while (true) {
                if (raf.read(header) < 60) break
                val name = String(header, 0, 16, Charsets.US_ASCII).trim().removeSuffix("/")
                val size = String(header, 48, 10, Charsets.US_ASCII).trim().toLong()
                if (name.startsWith("data.tar")) {
                    val start = raf.filePointer
                    val raw = LimitedInputStream(raf, start, size)
                    val payload: InputStream = when {
                        name.endsWith(".xz") -> XZInputStream(raw, 1 shl 18)
                        name.endsWith(".gz") -> java.util.zip.GZIPInputStream(raw)
                        else -> raw
                    }
                    payload.use { extractTar(it, destDir) }
                    return
                }
                raf.seek(raf.filePointer + size + (size and 1L))
            }
        }
        throw IOException("deb 包中没有 data.tar: ${debFile.name}")
    }

    /** Maps a payload path to a path relative to the install prefix, or null when it is an ancestor. */
    private fun rebase(rawName: String): String? {
        var name = rawName.removePrefix("./").trimEnd('/')
        if (name == TERMUX_PREFIX) return null
        if (name.startsWith(TERMUX_PREFIX + "/")) name = name.substring(TERMUX_PREFIX.length + 1)
        if (name.isEmpty() || name == "data" || name == "data/data") return null
        return name
    }

    private fun extractTar(input: InputStream, destDir: File) {
        val header = ByteArray(512)
        var longName: String? = null
        var longLink: String? = null
        while (true) {
            if (!readFully(input, header)) break
            if (header.all { it == 0.toByte() }) {
                if (!readFully(input, header)) break
                if (header.all { it == 0.toByte() }) break
            }
            var name = cstr(header, 0, 100)
            val mode = cstr(header, 100, 8).trim().toIntOrNull(8) ?: 420
            val size = cstr(header, 124, 12).trim().toLongOrNull(8) ?: 0L
            val type = header[156].toInt().toChar()
            val prefix = cstr(header, 345, 155)
            val linkName = cstr(header, 157, 100)
            if (prefix.isNotEmpty()) name = "$prefix/$name"

            when (type) {
                'L' -> { longName = readString(input, size); continue }
                'K' -> { longLink = readString(input, size); continue }
                'x', 'g' -> {
                    val pax = readString(input, size)
                    for (line in pax.split("\n")) {
                        val sp = line.indexOf(' ')
                        if (sp <= 0) continue
                        val kv = line.substring(sp + 1)
                        val eq = kv.indexOf('=')
                        if (eq <= 0) continue
                        val key = kv.substring(0, eq)
                        val value = kv.substring(eq + 1)
                        if (key == "path") longName = value
                        else if (key == "linkpath") longLink = value
                    }
                    continue
                }
            }

            val entryName = rebase(longName ?: name)
            val entryLink = longLink ?: linkName
            longName = null
            longLink = null

            if (entryName == null) {
                skipFully(input, size)
                skipPadding(input, size)
                continue
            }

            val target = File(destDir, entryName).normalize()
            val normalizedRoot = destDir.normalize().path + File.separator
            if (!(target.path + File.separator).startsWith(normalizedRoot)) {
                skipFully(input, size)
                skipPadding(input, size)
                continue
            }

            try {
                when (type) {
                    '5' -> target.mkdirs()
                    '2' -> {
                        target.parentFile?.mkdirs()
                        target.delete()
                        val linkTarget = if (entryLink.startsWith(TERMUX_ABS)) {
                            destDir.absolutePath + entryLink.substring(TERMUX_ABS.length)
                        } else entryLink
                        try {
                            Os.symlink(linkTarget, target.absolutePath)
                        } catch (e: Exception) {
                            val resolved = if (linkTarget.startsWith("/")) File(linkTarget) else File(target.parentFile, linkTarget)
                            if (resolved.exists() && resolved.isFile) resolved.copyTo(target, overwrite = true)
                        }
                        skipFully(input, size)
                    }
                    '1' -> {
                        target.parentFile?.mkdirs()
                        val src = File(destDir, entryLink.removePrefix(TERMUX_ABS + "/").removePrefix("./"))
                        target.delete()
                        if (src.exists()) src.copyTo(target, overwrite = true)
                        skipFully(input, size)
                    }
                    else -> {
                        target.parentFile?.mkdirs()
                        FileOutputStream(target).use { out -> copyN(input, out, size) }
                        applyMode(target, mode)
                    }
                }
            } catch (e: IOException) {
                throw e
            } catch (e: Exception) {
                throw IOException("解压 ${entryName} 失败: ${e.javaClass.simpleName}: ${e.message}", e)
            }
            skipPadding(input, size)
        }
    }

    private fun skipPadding(input: InputStream, size: Long) {
        if (size % 512L != 0L) skipFully(input, 512L - (size % 512L))
    }

    private fun applyMode(file: File, mode: Int) {
        file.setReadable(true, false)
        file.setWritable(true, false)
        if (mode and 0b001_001_001 != 0) file.setExecutable(true, false)
        else file.setExecutable(false, false)
    }

    private fun cstr(buf: ByteArray, off: Int, len: Int): String {
        var end = off
        val limit = minOf(off + len, buf.size)
        while (end < limit && buf[end] != 0.toByte()) end++
        return String(buf, off, end - off, Charsets.UTF_8).trim()
    }

    private fun readFully(input: InputStream, buf: ByteArray): Boolean {
        var off = 0
        while (off < buf.size) {
            val n = input.read(buf, off, buf.size - off)
            if (n < 0) return false
            off += n
        }
        return true
    }

    private fun readString(input: InputStream, size: Long): String {
        val out = java.io.ByteArrayOutputStream()
        copyN(input, out, size)
        skipPadding(input, size)
        // GNU long-name / pax payloads are NUL-terminated; a stray NUL makes the path invalid.
        return out.toString("UTF-8").substringBefore('\u0000')
    }

    private fun copyN(input: InputStream, out: java.io.OutputStream, n: Long) {
        val buf = ByteArray(1 shl 16)
        var left = n
        while (left > 0) {
            val want = minOf(left, buf.size.toLong()).toInt()
            val read = input.read(buf, 0, want)
            if (read < 0) throw IOException("deb 数据不完整")
            out.write(buf, 0, read)
            left -= read
        }
    }

    private fun skipFully(input: InputStream, n: Long) {
        var left = n
        val buf = ByteArray(1 shl 12)
        while (left > 0) {
            val read = input.read(buf, 0, minOf(left, buf.size.toLong()).toInt())
            if (read < 0) return
            left -= read
        }
    }

    private class LimitedInputStream(
        private val raf: java.io.RandomAccessFile,
        private val start: Long,
        private val length: Long
    ) : InputStream() {
        private var pos = 0L
        override fun read(): Int {
            val b = ByteArray(1)
            return if (read(b, 0, 1) == 1) b[0].toInt() and 0xff else -1
        }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (pos >= length) return -1
            val want = minOf(len.toLong(), length - pos).toInt()
            raf.seek(start + pos)
            val n = raf.read(b, off, want)
            if (n > 0) pos += n
            return n
        }
        override fun available(): Int = (length - pos).toInt()
    }
}
