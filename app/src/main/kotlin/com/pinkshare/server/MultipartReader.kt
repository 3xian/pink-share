package com.pinkshare.server

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

internal class MultipartReader(private val source: InputStream, boundary: String) {

    private val delimiter = ("\r\n--$boundary").toByteArray(Charsets.ISO_8859_1)
    private val failure = IntArray(delimiter.size)
    private val buf = ByteArray(1 shl 16)
    private var pos = 0
    private var limit = 0
    private var eof = false
    private var started = false
    private var finished = false
    private var suffixPending = false

    init {
        var i = 1
        while (i < delimiter.size) {
            if (delimiter[i] == delimiter[failure[i - 1]]) {
                failure[i] = failure[i - 1] + 1
            } else {
                failure[i] = 0
            }
            i++
        }
    }

    class Part(private val reader: MultipartReader, val headers: Map<String, String>) {

        val name: String? = disposition()?.get("name")
        val filename: String? = disposition()?.get("filename")
        val contentType: String? = headers["content-type"]?.trim()

        private var dispositionCache: Map<String, String>? = null

        private fun disposition(): Map<String, String>? {
            dispositionCache?.let { return it }
            val raw = headers["content-disposition"] ?: return null
            val parsed = parseHeaderParams(raw)
            dispositionCache = parsed
            return parsed
        }

        fun writeTo(out: OutputStream): Long {
            var total = 0L
            val ok = reader.scanToDelimiter { b, off, len ->
                out.write(b, off, len)
                total += len
            }
            if (!ok) throw IOException("multipart body truncated")
            reader.suffixPending = true
            return total
        }

        fun readText(limit: Int): String {
            val sink = java.io.ByteArrayOutputStream()
            var overflow = false
            val ok = reader.scanToDelimiter { b, off, len ->
                if (sink.size() + len > limit) overflow = true else sink.write(b, off, len)
            }
            if (!ok) throw IOException("multipart body truncated")
            reader.suffixPending = true
            return if (overflow) "" else String(sink.toByteArray(), Charsets.UTF_8)
        }
    }

    fun next(): Part? {
        if (finished) return null
        if (!started) {
            started = true
            buf[0] = '\r'.code.toByte()
            buf[1] = '\n'.code.toByte()
            limit = 2
            fill()
            if (!scanToDelimiter(null)) throw IOException("multipart preamble not found")
            if (!consumeDelimiterSuffix()) return null
        } else if (suffixPending) {
            suffixPending = false
            if (!consumeDelimiterSuffix()) return null
        }
        val headers = readHeaders()
        return Part(this, headers)
    }

    private fun readHeaders(): Map<String, String> {
        val headers = LinkedHashMap<String, String>()
        var total = 0
        while (true) {
            val line = readHeaderLine() ?: throw IOException("EOF in part headers")
            if (line.isEmpty()) break
            total += line.length
            if (total > 16 * 1024) throw IOException("part headers too large")
            val sep = line.indexOf(':')
            if (sep <= 0) continue
            headers[line.substring(0, sep).trim().lowercase()] = line.substring(sep + 1).trim()
        }
        return headers
    }

    private fun readHeaderLine(): String? {
        var scanned = pos
        while (true) {
            while (scanned < limit) {
                if (buf[scanned] == '\n'.code.toByte()) {
                    val end = if (scanned > pos && buf[scanned - 1] == '\r'.code.toByte()) scanned - 1 else scanned
                    val line = String(buf, pos, end - pos, Charsets.UTF_8)
                    pos = scanned + 1
                    return line
                }
                scanned++
            }
            if (scanned - pos > 8192) throw IOException("part header line too long")
            compact()
            if (!fill()) return null
            scanned = pos
        }
    }

    private fun consumeDelimiterSuffix(): Boolean {
        val a = readByte()
        val b = readByte()
        if (a == '-'.code.toByte() && b == '-'.code.toByte()) {
            finished = true
            return false
        }
        if (a != '\r'.code.toByte() || b != '\n'.code.toByte()) {
            throw IOException("malformed multipart delimiter suffix")
        }
        return true
    }

    private fun readByte(): Byte {
        if (pos == limit) {
            compact()
            if (!fill()) throw IOException("EOF after multipart delimiter")
        }
        return buf[pos++]
    }

    private fun compact() {
        if (pos == 0) return
        System.arraycopy(buf, pos, buf, 0, limit - pos)
        limit -= pos
        pos = 0
    }

    private fun fill(): Boolean {
        if (eof) return false
        if (limit == buf.size) return true
        val n = source.read(buf, limit, buf.size - limit)
        if (n < 0) {
            eof = true
            return false
        }
        limit += n
        return true
    }

    private fun scanToDelimiter(sink: ((ByteArray, Int, Int) -> Unit)?): Boolean {
        while (true) {
            var i = pos
            var emit = pos
            var state = 0
            while (i < limit) {
                val b = buf[i]
                while (state > 0 && b != delimiter[state]) state = failure[state]
                if (b == delimiter[state]) state++
                i++
                if (state == delimiter.size) {
                    val matchStart = i - delimiter.size
                    if (matchStart > emit) sink?.invoke(buf, emit, matchStart - emit)
                    pos = i
                    return true
                }
            }
            val safe = limit - state
            if (safe > emit) sink?.invoke(buf, emit, safe - emit)
            System.arraycopy(buf, safe, buf, 0, limit - safe)
            limit -= safe
            pos = 0
            if (eof) return false
            if (limit == buf.size) throw IOException("multipart buffer exhausted")
            val n = source.read(buf, limit, buf.size - limit)
            if (n < 0) {
                eof = true
                return false
            }
            limit += n
        }
    }

    companion object {
        fun boundaryOf(contentType: String?): String? {
            val ct = contentType ?: return null
            if (!ct.contains("multipart/form-data", ignoreCase = true)) return null
            val token = ct.split(';').firstOrNull { it.trim().startsWith("boundary=", ignoreCase = true) } ?: return null
            var value = token.substringAfter('=').trim()
            if (value.startsWith("\"") && value.endsWith("\"") && value.length >= 2) {
                value = value.substring(1, value.length - 1)
            }
            return value.takeIf { it.isNotEmpty() && it.length <= 200 }
        }

        fun parseHeaderParams(raw: String): Map<String, String> {
            val result = LinkedHashMap<String, String>()
            var i = 0
            while (i < raw.length) {
                val eq = raw.indexOf('=', i)
                if (eq < 0) break
                val key = raw.substring(i, eq).substringAfterLast(';').trim().lowercase()
                var j = eq + 1
                while (j < raw.length && raw[j] == ' ') j++
                if (j < raw.length && raw[j] == '"') {
                    val sb = StringBuilder()
                    j++
                    while (j < raw.length && raw[j] != '"') {
                        if (raw[j] == '\\' && j + 1 < raw.length) {
                            sb.append(raw[j + 1])
                            j += 2
                        } else {
                            sb.append(raw[j])
                            j++
                        }
                    }
                    if (key.isNotEmpty()) result[key] = sb.toString()
                    i = j + 1
                } else {
                    val end = raw.indexOf(';', j).let { if (it < 0) raw.length else it }
                    if (key.isNotEmpty()) result[key] = raw.substring(j, end).trim()
                    i = end + 1
                }
            }
            return result
        }
    }
}
