package com.pinkshare

import com.pinkshare.core.EventSink
import com.pinkshare.core.PayloadOpener
import com.pinkshare.core.PayloadSizer
import com.pinkshare.core.ServerEvent
import com.pinkshare.core.ShareRepository
import com.pinkshare.core.StaticAssets
import com.pinkshare.model.Origin
import com.pinkshare.model.SharedFile
import com.pinkshare.server.HttpServer
import com.pinkshare.server.ServerSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

class HttpServerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var uploadDir: File
    private lateinit var repository: ShareRepository
    private lateinit var server: HttpServer
    private lateinit var source: File
    private val events = ArrayList<ServerEvent>()
    private var port = 0

    @Before
    fun setUp() {
        uploadDir = folder.newFolder("inbox")
        repository = ShareRepository()
        source = File(folder.newFolder("src"), "hello world.bin")
        val payload = ByteArray(300_000) { (it % 251).toByte() }
        source.writeBytes(payload)

        server = HttpServer(
            registry = repository,
            opener = PayloadOpener { path -> File(path).takeIf { it.isFile }?.inputStream() },
            sizer = PayloadSizer { file -> if (file.payload == source.absolutePath) source.length() else File(file.payload).length() },
            assets = StaticAssets { path ->
                if (path == "index.html") "<html>pinkshare</html>".toByteArray() else null
            },
            uploadDir = uploadDir,
            settings = ServerSettings(deviceName = "Test", allowUpload = true),
            events = EventSink { events.add(it) }
        )
        port = server.start(19080)
    }

    private fun connect(path: String, method: String = "GET"): HttpURLConnection {
        val connection = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.instanceFollowRedirects = false
        return connection
    }

    private fun readAll(connection: HttpURLConnection): ByteArray = connection.inputStream.readBytes()

    private fun addPhoneFile(): SharedFile {
        val file = SharedFile(
            id = "abc123def456",
            name = "hello world.bin",
            size = source.length(),
            mime = "application/octet-stream",
            addedAt = System.currentTimeMillis(),
            uploader = "本机",
            origin = Origin.PHONE,
            payload = source.absolutePath
        )
        repository.add(file)
        return file
    }

    @Test
    fun servesIndexAndState() {
        val index = connect("/")
        assertEquals(200, index.responseCode)
        assertEquals("<html>pinkshare</html>", String(readAll(index), StandardCharsets.UTF_8))

        addPhoneFile()
        val state = connect("/api/state")
        assertEquals(200, state.responseCode)
        val body = String(readAll(state), StandardCharsets.UTF_8)
        assertTrue(body.contains("\"device\":\"Test\""))
        assertTrue(body.contains("hello world.bin"))
        assertTrue(body.contains("abc123def456"))
        server.stop()
    }

    @Test
    fun downloadsWholeFileAndCountsDownload() {
        val file = addPhoneFile()
        val connection = connect("/d/${file.id}")
        assertEquals(200, connection.responseCode)
        assertTrue(connection.getHeaderField("Content-Disposition").contains("attachment"))
        assertEquals("bytes", connection.getHeaderField("Accept-Ranges"))
        val bytes = readAll(connection)
        assertEquals(source.length(), bytes.size.toLong())
        assertTrue(bytes.contentEquals(source.readBytes()))
        assertEquals(1, repository.find(file.id)?.downloads)
        assertTrue(events.any { it is ServerEvent.Downloaded })
        server.stop()
    }

    @Test
    fun supportsRangeRequests() {
        val file = addPhoneFile()
        val connection = connect("/d/${file.id}")
        connection.setRequestProperty("Range", "bytes=100-199")
        assertEquals(206, connection.responseCode)
        assertEquals("bytes 100-199/${source.length()}", connection.getHeaderField("Content-Range"))
        val bytes = readAll(connection)
        assertEquals(100, bytes.size)
        val expected = source.readBytes().copyOfRange(100, 200)
        assertTrue(bytes.contentEquals(expected))
        assertEquals(0, repository.find(file.id)?.downloads)
        server.stop()
    }

    @Test
    fun rejectsOutOfBoundsRange() {
        val file = addPhoneFile()
        val connection = connect("/d/${file.id}")
        connection.setRequestProperty("Range", "bytes=999999999-")
        assertEquals(416, connection.responseCode)
        connection.disconnect()
        server.stop()
    }

    @Test
    fun headRequestHasNoBody() {
        val file = addPhoneFile()
        val connection = connect("/d/${file.id}", "HEAD")
        assertEquals(200, connection.responseCode)
        assertEquals(source.length(), connection.contentLengthLong)
        assertEquals(0, connection.inputStream.readBytes().size)
        server.stop()
    }

    @Test
    fun uploadsMultipartFiles() {
        val boundary = "----PinkShareTest${System.nanoTime()}"
        val content = "payload-with-ünïcode-名字.bin"
        val body = buildString {
            append("--$boundary\r\n")
            append("Content-Disposition: form-data; name=\"uploader\"\r\n\r\n")
            append("小明\r\n")
            append("--$boundary\r\n")
            append("Content-Disposition: form-data; name=\"files\"; filename=\"$content\"\r\n")
            append("Content-Type: application/octet-stream\r\n\r\n")
            append("DATA-BYTES")
            append("\r\n--$boundary--\r\n")
        }.replace("DATA-BYTES", "0123456789")

        val connection = connect("/upload", "POST")
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        connection.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }

        assertEquals(200, connection.responseCode)
        val response = String(readAll(connection), StandardCharsets.UTF_8)
        assertTrue(response.contains("\"ok\":true"))

        val uploaded = repository.list()
        assertEquals(1, uploaded.size)
        val file = uploaded.first()
        assertEquals(content, file.name)
        assertEquals("小明", file.uploader)
        assertEquals(Origin.VISITOR, file.origin)
        assertEquals(10L, file.size)
        assertTrue(File(file.payload).isFile)
        assertEquals("0123456789", File(file.payload).readText())

        val download = connect("/d/${file.id}")
        assertEquals(200, download.responseCode)
        assertTrue(download.getHeaderField("Content-Disposition").contains("filename*=UTF-8''"))
        assertEquals("0123456789", String(readAll(download), StandardCharsets.UTF_8))
        assertTrue(events.any { it is ServerEvent.Uploaded })
        server.stop()
    }

    @Test
    fun keepsLargeUploadIntactAcrossBufferBoundaries() {
        val boundary = "----PinkShareBig${System.nanoTime()}"
        val payload = ByteArray(400_000) { (it % 253).toByte() }
        val head = ("--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"files\"; filename=\"big.bin\"\r\n\r\n").toByteArray(StandardCharsets.UTF_8)
        val tail = "\r\n--$boundary--\r\n".toByteArray(StandardCharsets.UTF_8)

        val connection = connect("/upload", "POST")
        connection.doOutput = true
        connection.setFixedLengthStreamingMode(head.size + payload.size + tail.size)
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        connection.outputStream.use { out ->
            out.write(head)
            out.write(payload)
            out.write(tail)
        }

        assertEquals(200, connection.responseCode)
        val file = repository.list().first()
        assertEquals(payload.size.toLong(), file.size)
        assertTrue(File(file.payload).readBytes().contentEquals(payload))
        server.stop()
    }

    @Test
    fun rejectsTraversalAndUnknownRoutes() {
        val traversal = connect("/d/..%2F..%2Fetc%2Fpasswd")
        assertEquals(404, traversal.responseCode)
        val unknown = connect("/assets/../registry.json")
        assertEquals(404, unknown.responseCode)
        val method = connect("/api/state", "DELETE")
        assertEquals(405, method.responseCode)
        method.disconnect()
        server.stop()
    }

    @Test
    fun reportsMissingFiles() {
        val file = addPhoneFile()
        source.delete()
        val connection = connect("/d/${file.id}")
        assertEquals(500, connection.responseCode)
        connection.disconnect()
        server.stop()
    }

    @Test
    fun servesBundledWebAssets() {
        val webRoot = File("src/main/assets/web")
        val assetsServer = HttpServer(
            registry = repository,
            opener = PayloadOpener { null },
            sizer = PayloadSizer { -1L },
            assets = StaticAssets { path -> File(webRoot, path).takeIf { it.isFile }?.readBytes() },
            uploadDir = uploadDir,
            settings = ServerSettings(deviceName = "Test", allowUpload = true),
            events = EventSink { }
        )
        val assetsPort = assetsServer.start(19290)
        try {
            val index = URL("http://127.0.0.1:$assetsPort/").openConnection() as HttpURLConnection
            assertEquals(200, index.responseCode)
            assertTrue(index.getHeaderField("Content-Type").startsWith("text/html"))
            val html = String(index.inputStream.readBytes(), StandardCharsets.UTF_8)
            assertTrue(html.contains("PinkShare"))
            assertTrue(html.contains("/assets/app.js"))

            val css = URL("http://127.0.0.1:$assetsPort/assets/style.css").openConnection() as HttpURLConnection
            assertEquals(200, css.responseCode)
            assertTrue(css.getHeaderField("Content-Type").startsWith("text/css"))

            val js = URL("http://127.0.0.1:$assetsPort/assets/app.js").openConnection() as HttpURLConnection
            assertEquals(200, js.responseCode)
            assertTrue(js.getHeaderField("Content-Type").startsWith("application/javascript"))

            val logo = URL("http://127.0.0.1:$assetsPort/assets/logo.png").openConnection() as HttpURLConnection
            assertEquals(200, logo.responseCode)
            assertEquals("image/png", logo.getHeaderField("Content-Type"))
            assertTrue(logo.inputStream.readBytes().size > 1000)
        } finally {
            assetsServer.stop()
        }
    }

    @Test
    fun tracksVisitors() {
        connect("/api/state").inputStream.readBytes()
        val stats = server.stats()
        assertTrue(stats.activeVisitors >= 1)
        assertTrue(stats.totalRequests >= 1)
        assertNotNull(events.firstOrNull { it is ServerEvent.Visitor })
        server.stop()
        assertFalse(server.isRunning)
    }
}
