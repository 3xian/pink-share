package com.pinkshare.server

import com.pinkshare.core.EventSink
import com.pinkshare.core.FileRegistry
import com.pinkshare.core.PayloadOpener
import com.pinkshare.core.PayloadSizer
import com.pinkshare.core.ServerEvent
import com.pinkshare.core.StaticAssets
import com.pinkshare.model.Origin
import com.pinkshare.model.SharedFile
import com.pinkshare.util.Mime
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

@Serializable
data class ServerSettings(
    val deviceName: String = "PinkShare",
    val allowUpload: Boolean = true,
    val maxUploadBytes: Long = 20L * 1024 * 1024 * 1024
)

@Serializable
data class FileDto(
    val id: String,
    val name: String,
    val size: Long,
    val mime: String,
    val addedAt: Long,
    val uploader: String,
    val origin: String,
    val downloads: Int,
    val url: String
)

@Serializable
data class StateDto(
    val device: String,
    val allowUpload: Boolean,
    val visitors: Int,
    val files: List<FileDto>
)

@Serializable
data class UploadedDto(val id: String, val name: String, val size: Long)

@Serializable
data class UploadResultDto(
    val ok: Boolean,
    val files: List<UploadedDto>,
    val errors: List<String> = emptyList()
)

@Serializable
data class ErrorDto(val ok: Boolean = false, val error: String)

private data class ByteRange(val start: Long, val end: Long)

class HttpServer(
    private val registry: FileRegistry,
    private val opener: PayloadOpener,
    private val sizer: PayloadSizer,
    private val assets: StaticAssets,
    private val uploadDir: File,
    private val settings: ServerSettings,
    private val events: EventSink,
    private val json: Json = Json { encodeDefaults = true }
) {

    data class Stats(
        val running: Boolean,
        val port: Int,
        val startedAt: Long,
        val activeVisitors: Int,
        val totalRequests: Long,
        val bytesSent: Long,
        val bytesReceived: Long
    )

    private val serverSocket = AtomicReference<ServerSocket?>()
    private val activeSockets = ConcurrentHashMap.newKeySet<Socket>()
    private val visitors = ConcurrentHashMap<String, Long>()
    private val requests = AtomicLong()
    private val bytesSent = AtomicLong()
    private val bytesReceived = AtomicLong()
    private val assetCache = ConcurrentHashMap<String, ByteArray>()
    @Volatile private var startedAt = 0L
    @Volatile private var running = false

    private val executor = ThreadPoolExecutor(
        6, 32, 30, TimeUnit.SECONDS,
        SynchronousQueue(),
        java.util.concurrent.ThreadFactory { r -> Thread(r, "pinkshare-conn").apply { isDaemon = true } },
        ThreadPoolExecutor.AbortPolicy()
    )

    val isRunning: Boolean get() = running
    val port: Int get() = serverSocket.get()?.localPort ?: 0

    fun start(requestedPort: Int): Int {
        check(!running) { "server already running" }
        var socket: ServerSocket? = null
        var lastError: IOException? = null
        for (candidate in requestedPort until requestedPort + 20) {
            try {
                socket = ServerSocket().apply {
                    reuseAddress = true
                    receiveBufferSize = 1 shl 16
                    bind(InetSocketAddress(candidate), 64)
                }
                break
            } catch (e: IOException) {
                lastError = e
            }
        }
        socket ?: throw IOException("无法绑定端口 $requestedPort–${requestedPort + 19}", lastError)
        serverSocket.set(socket)
        startedAt = System.currentTimeMillis()
        running = true
        Thread({ acceptLoop(socket) }, "pinkshare-accept").apply { isDaemon = true }.start()
        return socket.localPort
    }

    fun stop() {
        running = false
        runCatching { serverSocket.getAndSet(null)?.close() }
        activeSockets.forEach { runCatching { it.close() } }
        activeSockets.clear()
        executor.shutdownNow()
        visitors.clear()
    }

    fun stats(): Stats = Stats(
        running = running,
        port = port,
        startedAt = startedAt,
        activeVisitors = visitors.entries.count { System.currentTimeMillis() - it.value < VISITOR_WINDOW_MS },
        totalRequests = requests.get(),
        bytesSent = bytesSent.get(),
        bytesReceived = bytesReceived.get()
    )

    private fun acceptLoop(socket: ServerSocket) {
        while (running) {
            val client = try {
                socket.accept()
            } catch (e: IOException) {
                if (running) continue else break
            }
            activeSockets.add(client)
            try {
                executor.execute { serveConnection(client) }
            } catch (e: RejectedExecutionException) {
                runCatching { client.close() }
                activeSockets.remove(client)
            }
        }
    }

    private fun serveConnection(socket: Socket) {
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = IDLE_TIMEOUT_MS
            val input = BufferedInputStream(socket.getInputStream(), 1 shl 14)
            val out = BufferedOutputStream(socket.getOutputStream(), 1 shl 16)
            val client = socket.inetAddress?.hostAddress ?: "-"
            var served = 0
            while (running && served < MAX_REQUESTS_PER_CONNECTION) {
                val request = try {
                    Http.readRequest(input) ?: break
                } catch (e: SocketTimeoutException) {
                    break
                } catch (e: HttpException) {
                    sendError(out, e.status, e.message ?: "error")
                    break
                } catch (e: IOException) {
                    break
                }
                served++
                requests.incrementAndGet()
                touchVisitor(client)
                val keepAlive = try {
                    route(request, input, out, client)
                } catch (e: HttpException) {
                    runCatching { sendError(out, e.status, e.message ?: "error") }
                    false
                } catch (e: IOException) {
                    false
                }
                runCatching { out.flush() }
                if (!keepAlive) break
            }
        } catch (e: IOException) {
            // connection reset or closed by peer
        } finally {
            runCatching { socket.close() }
            activeSockets.remove(socket)
        }
    }

    private fun route(request: Request, input: InputStream, out: OutputStream, client: String): Boolean {
        val path = request.path
        return when {
            path == "/" || path == "/index.html" -> serveStatic(request, out, "index.html")
            path.startsWith("/assets/") -> serveStatic(request, out, path.removePrefix("/assets/"))
            path == "/api/state" -> serveState(request, out)
            path == "/upload" -> handleUpload(request, input, out, client)
            path.startsWith("/d/") -> serveDownload(request, out, path.removePrefix("/d/"), client)
            else -> {
                sendError(out, 404, "not found")
                !request.hasBody
            }
        }
    }

    private fun serveStatic(request: Request, out: OutputStream, name: String): Boolean {
        if (request.method != "GET" && request.method != "HEAD") {
            sendError(out, 405, "method not allowed")
            return false
        }
        if (!SAFE_ASSET_NAME.matches(name)) {
            sendError(out, 404, "not found")
            return true
        }
        val bytes = assetCache.getOrPut(name) { assets.read(name) } ?: run {
            sendError(out, 404, "not found")
            return true
        }
        val etag = "\"${name.hashCode().toUInt().toString(16)}-${bytes.size.toString(16)}\""
        val mime = mimeOf(name)
        val contentType = if (mime.startsWith("text/") || mime == "application/javascript" || mime == "image/svg+xml") {
            "$mime; charset=utf-8"
        } else {
            mime
        }
        if (request.headers["if-none-match"]?.contains(etag) == true) {
            Http.writeHead(
                out, 304,
                listOf("ETag" to etag, "Cache-Control" to "no-cache"),
                0L, chunked = false, keepAlive = true
            )
            return true
        }
        val keepAlive = !request.hasBody
        Http.writeHead(
            out, 200,
            listOf(
                "Content-Type" to contentType,
                "Cache-Control" to "no-cache",
                "ETag" to etag,
                "X-Content-Type-Options" to "nosniff"
            ),
            bytes.size.toLong(), chunked = false, keepAlive = keepAlive
        )
        if (!request.isHead) out.write(bytes)
        return keepAlive
    }

    private fun serveState(request: Request, out: OutputStream): Boolean {
        if (request.method != "GET" && request.method != "HEAD") {
            sendError(out, 405, "method not allowed")
            return false
        }
        val now = System.currentTimeMillis()
        val state = StateDto(
            device = settings.deviceName,
            allowUpload = settings.allowUpload,
            visitors = visitors.entries.count { now - it.value < VISITOR_WINDOW_MS },
            files = registry.list().map { it.toDto() }
        )
        val body = json.encodeToString(state).toByteArray(Charsets.UTF_8)
        val keepAlive = !request.hasBody
        Http.writeHead(
            out, 200,
            listOf(
                "Content-Type" to "application/json; charset=utf-8",
                "Cache-Control" to "no-store",
                "X-Content-Type-Options" to "nosniff"
            ),
            body.size.toLong(), chunked = false, keepAlive = keepAlive
        )
        if (!request.isHead) out.write(body)
        return keepAlive
    }

    private fun serveDownload(request: Request, out: OutputStream, id: String, client: String): Boolean {
        if (request.method != "GET" && request.method != "HEAD") {
            sendError(out, 405, "method not allowed")
            return false
        }
        if (!SAFE_ID.matches(id)) {
            sendError(out, 404, "not found")
            return true
        }
        val file = registry.find(id) ?: run {
            sendError(out, 404, "not found")
            return true
        }
        val stream = opener.open(file.payload) ?: run {
            sendError(out, 500, "file unavailable")
            return true
        }
        stream.use { source ->
            val total = sizer.lengthOf(file)
            val range = if (total >= 0) parseRange(request.headers["range"], total) else null
            val inline = request.query["inline"] == "1" && isInlineSafe(file.mime)
            val disposition = contentDisposition(file.name, inline)
            val common = listOf(
                "Content-Type" to file.mime,
                "Content-Disposition" to disposition,
                "Accept-Ranges" to "bytes",
                "ETag" to "\"${file.id}-${file.size}-${file.addedAt}\"",
                "Last-Modified" to Http.rfc1123(file.addedAt),
                "X-Content-Type-Options" to "nosniff",
                "Cache-Control" to "private, max-age=0"
            )
            val keepAlive = !request.hasBody
            if (total < 0) {
                Http.writeHead(out, 200, common, -1L, chunked = true, keepAlive = false)
                if (request.isHead) return true
                val chunked = ChunkedOutputStream(out)
                val sent = copy(source, chunked, Long.MAX_VALUE)
                chunked.finish()
                bytesSent.addAndGet(sent)
                return false
            }
            val start = range?.start ?: 0L
            val end = range?.end ?: (total - 1).coerceAtLeast(0L)
            val length = if (total == 0L) 0L else end - start + 1
            val headers = if (range != null) {
                common + ("Content-Range" to "bytes $start-$end/$total")
            } else {
                common
            }
            Http.writeHead(out, if (range != null) 206 else 200, headers, length, chunked = false, keepAlive = keepAlive)
            if (request.isHead) return keepAlive
            var skipped = 0L
            while (skipped < start) {
                val want = minOf(SKIP_BUFFER.size.toLong(), start - skipped).toInt()
                val n = source.read(SKIP_BUFFER, 0, want)
                if (n < 0) throw IOException("source shorter than declared length")
                skipped += n
            }
            val sent = copy(source, out, length)
            bytesSent.addAndGet(sent)
            if (range == null && sent == length) {
                registry.recordDownload(file.id)
                events.onEvent(ServerEvent.Downloaded(file.id, file.name, file.size, client, System.currentTimeMillis()))
            }
            return keepAlive
        }
    }

    private fun handleUpload(request: Request, input: InputStream, out: OutputStream, client: String): Boolean {
        if (request.method != "POST") {
            sendError(out, 405, "method not allowed")
            return false
        }
        if (!settings.allowUpload) {
            sendError(out, 403, "upload disabled")
            return false
        }
        val boundary = MultipartReader.boundaryOf(request.headers["content-type"])
        if (boundary == null) {
            sendError(out, 400, "expected multipart/form-data")
            return false
        }
        val declared = request.contentLength
        if (declared > settings.maxUploadBytes) {
            sendError(out, 413, "payload too large")
            return false
        }
        if (!request.isChunked && declared < 0) {
            sendError(out, 411, "length required")
            return false
        }
        if (request.expectsContinue) {
            out.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
            out.flush()
        }
        if (!uploadDir.exists() && !uploadDir.mkdirs()) {
            sendError(out, 500, "storage unavailable")
            return false
        }
        if (declared > 0 && declared > uploadDir.usableSpace) {
            sendError(out, 507, "insufficient storage")
            return false
        }

        val sized = if (request.isChunked) null else LimitedInputStream(input, declared)
        val body: InputStream = sized ?: ChunkedInputStream(input)
        val reader = MultipartReader(body, boundary)
        val uploaded = ArrayList<UploadedDto>()
        val errors = ArrayList<String>()
        var uploader = "访客"
        var consumed = false
        try {
            while (true) {
                val part = reader.next() ?: break
                val filename = part.filename
                if (filename == null) {
                    val field = part.name
                    val value = part.readText(4096)
                    if (field == "uploader" && value.isNotBlank()) uploader = sanitizeName(value).take(24)
                    continue
                }
                val safeName = sanitizeFileName(filename)
                val id = randomId()
                val target = File(uploadDir, id)
                val temp = File(uploadDir, "$id.part")
                try {
                    var size = 0L
                    temp.outputStream().buffered(1 shl 16).use { sink ->
                        size = part.writeTo(sink)
                    }
                    if (size > settings.maxUploadBytes) {
                        temp.delete()
                        errors += "$safeName 超出大小限制"
                        continue
                    }
                    if (!temp.renameTo(target)) {
                        temp.copyTo(target, overwrite = true)
                        temp.delete()
                    }
                    val mime = part.contentType?.takeIf { it.startsWith("image/") || it.startsWith("video/") || it.startsWith("audio/") || it == "application/pdf" }
                        ?: mimeOf(safeName)
                    registry.add(
                        SharedFile(
                            id = id,
                            name = uniqueName(safeName),
                            size = size,
                            mime = mime,
                            addedAt = System.currentTimeMillis(),
                            uploader = uploader,
                            origin = Origin.VISITOR,
                            payload = target.absolutePath
                        )
                    )
                    uploaded += UploadedDto(id, safeName, size)
                    events.onEvent(ServerEvent.Uploaded(id, safeName, size, client, System.currentTimeMillis()))
                } catch (e: IOException) {
                    temp.delete()
                    errors += "$safeName 上传失败"
                    throw e
                }
            }
            consumed = true
        } finally {
            if (declared > 0) bytesReceived.addAndGet(declared)
        }
        val payload = json.encodeToString(UploadResultDto(ok = true, files = uploaded, errors = errors))
            .toByteArray(Charsets.UTF_8)
        val keepAlive = consumed && sized != null && sized.drain()
        Http.writeHead(
            out, 200,
            listOf("Content-Type" to "application/json; charset=utf-8", "X-Content-Type-Options" to "nosniff"),
            payload.size.toLong(), chunked = false, keepAlive = keepAlive
        )
        out.write(payload)
        return keepAlive
    }

    private fun uniqueName(name: String): String {
        val existing = registry.list().map { it.name }.toHashSet()
        if (!existing.contains(name)) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 2
        while (existing.contains("$base ($i)$ext")) i++
        return "$base ($i)$ext"
    }

    private fun touchVisitor(client: String) {
        val now = System.currentTimeMillis()
        if (visitors.put(client, now) == null) {
            events.onEvent(ServerEvent.Visitor(client, now))
        }
        if (visitors.size > 256) {
            visitors.entries.removeIf { now - it.value > VISITOR_PRUNE_MS }
        }
    }

    private fun sendError(out: OutputStream, status: Int, message: String) {
        val body = json.encodeToString(ErrorDto(error = message)).toByteArray(Charsets.UTF_8)
        runCatching {
            Http.writeHead(
                out, status,
                listOf("Content-Type" to "application/json; charset=utf-8"),
                body.size.toLong(), chunked = false, keepAlive = false
            )
            out.write(body)
            out.flush()
        }
    }

    private fun copy(source: InputStream, sink: OutputStream, limit: Long): Long {
        val buffer = ByteArray(1 shl 16)
        var remaining = limit
        var total = 0L
        while (remaining > 0) {
            val want = minOf(buffer.size.toLong(), remaining).toInt()
            val n = source.read(buffer, 0, want)
            if (n < 0) break
            sink.write(buffer, 0, n)
            remaining -= n
            total += n
        }
        return total
    }

    private fun parseRange(header: String?, total: Long): ByteRange? {
        val raw = header?.trim() ?: return null
        if (!raw.startsWith("bytes=", ignoreCase = true)) return null
        if (raw.contains(',')) return null
        if (total <= 0L) throw HttpException(416, "Range Not Satisfiable", "empty file")
        val spec = raw.substring(6).trim()
        val dash = spec.indexOf('-')
        if (dash < 0) return null
        val fromText = spec.substring(0, dash).trim()
        val toText = spec.substring(dash + 1).trim()
        val start: Long
        val end: Long
        if (fromText.isEmpty()) {
            val suffix = toText.toLongOrNull() ?: return null
            if (suffix <= 0) throw HttpException(416, "Range Not Satisfiable", "bad suffix range")
            start = (total - suffix).coerceAtLeast(0L)
            end = total - 1
        } else {
            start = fromText.toLongOrNull() ?: return null
            end = if (toText.isEmpty()) total - 1 else (toText.toLongOrNull() ?: return null).coerceAtMost(total - 1)
            if (start > end || start >= total) {
                throw HttpException(416, "Range Not Satisfiable", "range out of bounds")
            }
        }
        return ByteRange(start, end)
    }

    private fun SharedFile.toDto() = FileDto(
        id = id,
        name = name,
        size = size,
        mime = mime,
        addedAt = addedAt,
        uploader = uploader,
        origin = if (origin == Origin.PHONE) "phone" else "visitor",
        downloads = downloads,
        url = "/d/$id"
    )

    private companion object {
        const val IDLE_TIMEOUT_MS = 30_000
        const val MAX_REQUESTS_PER_CONNECTION = 200
        const val VISITOR_WINDOW_MS = 120_000L
        const val VISITOR_PRUNE_MS = 10 * 60_000L
        val SAFE_ASSET_NAME = Regex("^[A-Za-z0-9._-]{1,64}$")
        val SAFE_ID = Regex("^[A-Za-z0-9]{6,40}$")
        val SKIP_BUFFER = ByteArray(1 shl 16)

        fun randomId(): String {
            val bytes = ByteArray(8)
            java.security.SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun mimeOf(name: String): String = Mime.of(name)

        fun isInlineSafe(mime: String): Boolean =
            mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/") ||
                mime == "application/pdf"

        fun sanitizeFileName(raw: String): String {
            var name = raw.substringAfterLast('/').substringAfterLast('\\')
            name = name.map { if (it.code < 32 || it.code == 127) ' ' else it }.joinToString("").trim()
            if (name.isEmpty() || name == "." || name == "..") name = "file"
            if (name.length > 180) {
                val dot = name.lastIndexOf('.')
                name = if (dot > 0 && name.length - dot <= 12) {
                    name.take(180 - (name.length - dot)) + name.substring(dot)
                } else {
                    name.take(180)
                }
            }
            return name
        }

        fun sanitizeName(raw: String): String =
            raw.map { if (it.isLetterOrDigit() || it == ' ' || it == '_' || it == '-') it else ' ' }
                .joinToString("").trim()

        fun contentDisposition(name: String, inline: Boolean): String {
            val ascii = name.map { if (it.code in 32..126 && it != '"' && it != '\\') it else '_' }.joinToString("")
            val encoded = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
            return "${if (inline) "inline" else "attachment"}; filename=\"$ascii\"; filename*=UTF-8''$encoded"
        }
    }
}
