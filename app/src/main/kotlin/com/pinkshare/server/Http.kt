package com.pinkshare.server

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

internal class HttpException(val status: Int, val reason: String, message: String) : IOException(message)

internal class Request(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val version: String,
    val headers: Map<String, String>
) {
    val isHead: Boolean get() = method == "HEAD"
    val contentLength: Long get() = headers["content-length"]?.trim()?.toLongOrNull() ?: -1L
    val isChunked: Boolean get() = headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true
    val hasBody: Boolean get() = isChunked || contentLength > 0
    val expectsContinue: Boolean get() = headers["expect"]?.trim()?.equals("100-continue", ignoreCase = true) == true
}

internal object Http {

    fun readLine(input: InputStream, max: Int): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) {
                if (sb.isEmpty()) return null
                throw HttpException(400, "Bad Request", "unexpected EOF in request line")
            }
            if (b == '\n'.code) {
                if (sb.isNotEmpty() && sb[sb.length - 1] == '\r') sb.setLength(sb.length - 1)
                return sb.toString()
            }
            if (sb.length >= max) throw HttpException(431, "Request Header Fields Too Large", "line too long")
            sb.append(b.toChar())
        }
    }

    fun readRequest(input: InputStream): Request? {
        var requestLine = readLine(input, 8192) ?: return null
        var guard = 0
        while (requestLine.isEmpty()) {
            if (++guard > 4) return null
            requestLine = readLine(input, 8192) ?: return null
        }
        val parts = requestLine.split(' ')
        if (parts.size < 2) throw HttpException(400, "Bad Request", "malformed request line")
        val method = parts[0].uppercase()
        val target = parts[1]
        val version = if (parts.size > 2) parts[2] else "HTTP/1.0"

        val headers = LinkedHashMap<String, String>()
        var count = 0
        var total = 0
        while (true) {
            val line = readLine(input, 8192) ?: throw HttpException(400, "Bad Request", "EOF in headers")
            if (line.isEmpty()) break
            total += line.length
            if (++count > 100 || total > 32 * 1024) {
                throw HttpException(431, "Request Header Fields Too Large", "headers too large")
            }
            val sep = line.indexOf(':')
            if (sep <= 0) continue
            val name = line.substring(0, sep).trim().lowercase()
            val value = line.substring(sep + 1).trim()
            val existing = headers[name]
            headers[name] = if (existing == null) value else "$existing, $value"
        }

        val qIndex = target.indexOf('?')
        val rawPath = if (qIndex >= 0) target.substring(0, qIndex) else target
        val rawQuery = if (qIndex >= 0) target.substring(qIndex + 1) else ""
        val path = try {
            percentDecode(rawPath, plusAsSpace = false)
        } catch (e: IllegalArgumentException) {
            throw HttpException(400, "Bad Request", "bad path")
        }
        val query = LinkedHashMap<String, String>()
        if (rawQuery.isNotEmpty()) {
            rawQuery.split('&').forEach { pair ->
                if (pair.isEmpty()) return@forEach
                val eq = pair.indexOf('=')
                val key = if (eq >= 0) pair.substring(0, eq) else pair
                val value = if (eq >= 0) pair.substring(eq + 1) else ""
                runCatching {
                    query[percentDecode(key, plusAsSpace = true)] = percentDecode(value, plusAsSpace = true)
                }
            }
        }
        return Request(method, path, query, version, headers)
    }

    fun percentDecode(value: String, plusAsSpace: Boolean): String {
        if (value.indexOf('%') < 0 && !(plusAsSpace && value.indexOf('+') >= 0)) return value
        val bytes = java.io.ByteArrayOutputStream(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            when {
                c == '%' -> {
                    if (i + 2 >= value.length) throw IllegalArgumentException("truncated escape")
                    val hex = value.substring(i + 1, i + 3)
                    val code = hex.toIntOrNull(16) ?: throw IllegalArgumentException("bad escape")
                    bytes.write(code)
                    i += 3
                }
                c == '+' && plusAsSpace -> {
                    bytes.write(' '.code)
                    i++
                }
                else -> {
                    bytes.write(c.toString().toByteArray(Charsets.UTF_8))
                    i++
                }
            }
        }
        return String(bytes.toByteArray(), Charsets.UTF_8)
    }

    fun rfc1123(millis: Long): String =
        java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME
            .format(java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC))

    fun statusLine(status: Int): String = when (status) {
        200 -> "OK"
        206 -> "Partial Content"
        304 -> "Not Modified"
        400 -> "Bad Request"
        403 -> "Forbidden"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        408 -> "Request Timeout"
        413 -> "Payload Too Large"
        416 -> "Range Not Satisfiable"
        431 -> "Request Header Fields Too Large"
        500 -> "Internal Server Error"
        503 -> "Service Unavailable"
        507 -> "Insufficient Storage"
        else -> "OK"
    }

    fun writeHead(
        out: OutputStream,
        status: Int,
        headers: List<Pair<String, String>>,
        length: Long,
        chunked: Boolean,
        keepAlive: Boolean
    ) {
        val sb = StringBuilder(512)
        sb.append("HTTP/1.1 ").append(status).append(' ').append(statusLine(status)).append("\r\n")
        sb.append("Date: ").append(rfc1123(System.currentTimeMillis())).append("\r\n")
        sb.append("Server: PinkShare\r\n")
        sb.append(if (chunked) "Transfer-Encoding: chunked\r\n" else "Content-Length: $length\r\n")
        sb.append(if (keepAlive) "Connection: keep-alive\r\n" else "Connection: close\r\n")
        headers.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\r\n") }
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
    }
}

internal class ChunkedInputStream(private val source: InputStream) : InputStream() {

    private var remaining = 0L
    private var finished = false

    override fun read(): Int {
        val one = ByteArray(1)
        val n = read(one, 0, 1)
        return if (n <= 0) -1 else one[0].toInt() and 0xFF
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (finished) return -1
        if (remaining == 0L && !nextChunk()) return -1
        val n = source.read(b, off, minOf(len.toLong(), remaining).toInt())
        if (n < 0) throw EOFException("truncated chunk")
        remaining -= n
        return n
    }

    private fun nextChunk(): Boolean {
        if (finished) return false
        var line = Http.readLine(source, 1024) ?: throw EOFException("missing chunk size")
        while (line.isEmpty()) line = Http.readLine(source, 1024) ?: throw EOFException("missing chunk size")
        val size = line.substringBefore(';').trim().toLongOrNull(16) ?: throw IOException("bad chunk size")
        if (size == 0L) {
            finished = true
            while (true) {
                val trailer = Http.readLine(source, 1024) ?: break
                if (trailer.isEmpty()) break
            }
            return false
        }
        remaining = size
        return true
    }
}

internal class ChunkedOutputStream(private val sink: OutputStream) : OutputStream() {

    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

    override fun write(b: ByteArray, off: Int, len: Int) {
        if (len == 0) return
        sink.write("${len.toString(16)}\r\n".toByteArray(Charsets.ISO_8859_1))
        sink.write(b, off, len)
        sink.write("\r\n".toByteArray(Charsets.ISO_8859_1))
    }

    override fun flush() = sink.flush()

    fun finish() {
        sink.write("0\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
        sink.flush()
    }
}

internal class LimitedInputStream(private val source: InputStream, private val limit: Long) : InputStream() {

    var remaining: Long = limit
        private set

    override fun read(): Int {
        if (remaining <= 0) return -1
        val b = source.read()
        if (b >= 0) remaining--
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (remaining <= 0) return -1
        val want = minOf(len.toLong(), remaining).toInt()
        val n = source.read(b, off, want)
        if (n > 0) remaining -= n
        return n
    }

    fun drain(maxBytes: Int = 4096): Boolean {
        val buffer = ByteArray(64)
        while (remaining > 0) {
            if (remaining > maxBytes) return false
            val n = source.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (n < 0) {
                remaining = 0
                break
            }
            remaining -= n
        }
        return true
    }
}
