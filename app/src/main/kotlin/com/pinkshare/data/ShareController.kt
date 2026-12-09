package com.pinkshare.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import com.pinkshare.core.EventSink
import com.pinkshare.core.ServerEvent
import com.pinkshare.core.ShareRepository
import com.pinkshare.model.Origin
import com.pinkshare.model.SharedFile
import com.pinkshare.net.LanAddresses
import com.pinkshare.server.HttpServer
import com.pinkshare.server.ServerSettings
import com.pinkshare.service.ShareService
import com.pinkshare.util.Ids
import com.pinkshare.util.asHumanSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class LanUrl(
    val interfaceName: String,
    val host: String,
    val url: String
)

data class ShareState(
    val running: Boolean = false,
    val starting: Boolean = false,
    val port: Int = 0,
    val urls: List<LanUrl> = emptyList(),
    val error: String? = null,
    val stats: HttpServer.Stats? = null
) {
    val primaryUrl: LanUrl? get() = urls.firstOrNull()
}

enum class ActivityKind { DOWNLOAD, UPLOAD, VISITOR, ADDED, REMOVED, SERVER }

data class ActivityItem(
    val id: Long,
    val kind: ActivityKind,
    val title: String,
    val subtitle: String,
    val at: Long
)

class ShareController(context: Context) {

    private val app = context.applicationContext
    private val resolver = app.contentResolver
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val settingsStore = SettingsStore(app)
    private val localResolver = LocalFileResolver(resolver)
    private val opener = AndroidPayloadOpener(resolver)
    private val sizer = AndroidPayloadSizer(resolver)
    private val assets = AssetProvider(app)
    private val uploadDir = File(app.filesDir, "inbox")

    val repository = ShareRepository(JsonRegistryStore(File(app.filesDir, "registry.json")))

    private val _files = MutableStateFlow(repository.list())
    val files: StateFlow<List<SharedFile>> = _files.asStateFlow()

    private val _state = MutableStateFlow(ShareState())
    val state: StateFlow<ShareState> = _state.asStateFlow()

    private val _settings = MutableStateFlow(settingsStore.current())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private val _activities = MutableStateFlow<List<ActivityItem>>(emptyList())
    val activities: StateFlow<List<ActivityItem>> = _activities.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    @Volatile
    private var server: HttpServer? = null
    private var pollJob: Job? = null
    private var activitySeq = 0L

    private val eventSink = EventSink { event ->
        val item = when (event) {
            is ServerEvent.Downloaded -> ActivityItem(
                nextId(), ActivityKind.DOWNLOAD, event.fileName,
                "${event.client} 下载了 ${event.size.asHumanSize()}", event.at
            )
            is ServerEvent.Uploaded -> ActivityItem(
                nextId(), ActivityKind.UPLOAD, event.fileName,
                "${event.client} 上传了 ${event.size.asHumanSize()}", event.at
            )
            is ServerEvent.Visitor -> ActivityItem(
                nextId(), ActivityKind.VISITOR, "新访客接入", "来自 ${event.client}", event.at
            )
        }
        pushActivity(item)
    }

    init {
        repository.addListener { _files.value = repository.list() }
        scope.launch(Dispatchers.IO) {
            cleanupStorage()
            validateEntries()
        }
    }

    fun start() {
        if (_state.value.running || _state.value.starting) return
        _state.update { it.copy(starting = true, error = null) }
        startService()
        scope.launch(Dispatchers.IO) {
            try {
                val settings = settingsStore.current()
                val created = HttpServer(
                    registry = repository,
                    opener = opener,
                    sizer = sizer,
                    assets = assets,
                    uploadDir = uploadDir,
                    settings = ServerSettings(
                        deviceName = settings.deviceName,
                        allowUpload = settings.allowUpload
                    ),
                    events = eventSink
                )
                val port = created.start(settings.port)
                server = created
                _state.update {
                    it.copy(running = true, starting = false, port = port, urls = urlsFor(port), stats = created.stats())
                }
                pushActivity(
                    ActivityItem(nextId(), ActivityKind.SERVER, "分享已开启", "端口 $port", System.currentTimeMillis())
                )
                startPolling()
            } catch (e: Exception) {
                _state.update { it.copy(starting = false, error = e.message ?: "启动失败") }
                stopService()
            }
        }
    }

    fun stop() {
        pollJob?.cancel()
        pollJob = null
        server?.stop()
        server = null
        _state.value = ShareState()
        stopService()
        pushActivity(
            ActivityItem(nextId(), ActivityKind.SERVER, "分享已关闭", "局域网地址已停止服务", System.currentTimeMillis())
        )
    }

    fun addUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            var added = 0
            uris.forEach { uri ->
                runCatching {
                    if (repository.list().any { it.payload == uri.toString() }) return@runCatching
                    val meta = localResolver.resolve(uri) ?: return@runCatching
                    runCatching {
                        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    repository.add(
                        SharedFile(
                            id = Ids.next(),
                            name = uniqueName(meta.name),
                            size = meta.size,
                            mime = meta.mime,
                            addedAt = System.currentTimeMillis(),
                            uploader = "本机",
                            origin = Origin.PHONE,
                            payload = uri.toString()
                        )
                    )
                    added++
                }
            }
            if (added > 0) {
                pushActivity(
                    ActivityItem(
                        nextId(), ActivityKind.ADDED, "添加了 $added 个文件",
                        "来自本机文件选择", System.currentTimeMillis()
                    )
                )
            }
            _messages.tryEmit(if (added > 0) "已添加 $added 个文件" else "没有可添加的新文件")
        }
    }

    fun remove(id: String) {
        val removed = repository.remove(id) ?: return
        scope.launch(Dispatchers.IO) {
            if (removed.origin == Origin.VISITOR) {
                runCatching { File(removed.payload).delete() }
            } else {
                runCatching {
                    resolver.releasePersistableUriPermission(
                        Uri.parse(removed.payload), Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
        }
        pushActivity(
            ActivityItem(nextId(), ActivityKind.REMOVED, removed.name, "已从分享列表移除", System.currentTimeMillis())
        )
    }

    fun clear() {
        val all = repository.list()
        if (all.isEmpty()) return
        repository.clear()
        scope.launch(Dispatchers.IO) {
            all.forEach { file ->
                if (file.origin == Origin.VISITOR) {
                    runCatching { File(file.payload).delete() }
                } else {
                    runCatching {
                        resolver.releasePersistableUriPermission(
                            Uri.parse(file.payload), Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                }
            }
        }
        pushActivity(
            ActivityItem(nextId(), ActivityKind.REMOVED, "清空分享列表", "共移除 ${all.size} 个文件", System.currentTimeMillis())
        )
        _messages.tryEmit("已清空 ${all.size} 个文件")
    }

    fun setPort(port: Int) {
        settingsStore.setPort(port)
        _settings.value = settingsStore.current()
        if (_state.value.running) {
            stop()
            start()
        }
    }

    fun setAllowUpload(enabled: Boolean) {
        settingsStore.setAllowUpload(enabled)
        _settings.value = settingsStore.current()
        if (_state.value.running) {
            stop()
            start()
        }
    }

    fun setDeviceName(name: String) {
        settingsStore.setDeviceName(name)
        _settings.value = settingsStore.current()
        if (_state.value.running) {
            stop()
            start()
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                val current = server ?: break
                val port = current.port
                _state.update { it.copy(stats = current.stats(), urls = urlsFor(port)) }
                delay(1000)
            }
        }
    }

    private fun urlsFor(port: Int): List<LanUrl> =
        LanAddresses.collect().map { LanUrl(it.interfaceName, it.host, "http://${it.host}:$port") }

    private fun startService() {
        runCatching {
            ContextCompat.startForegroundService(app, Intent(app, ShareService::class.java))
        }
    }

    private fun stopService() {
        runCatching { app.stopService(Intent(app, ShareService::class.java)) }
    }

    private fun uniqueName(name: String): String {
        val existing = repository.list().map { it.name }.toHashSet()
        if (!existing.contains(name)) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var index = 2
        while (existing.contains("$base ($index)$ext")) index++
        return "$base ($index)$ext"
    }

    private fun validateEntries() {
        val current = repository.list()
        var dropped = 0
        current.forEach { file ->
            val alive = if (file.origin == Origin.PHONE) {
                runCatching { opener.open(file.payload)?.use { true } ?: false }.getOrDefault(false)
            } else {
                File(file.payload).isFile
            }
            if (!alive) {
                repository.remove(file.id)
                dropped++
            }
        }
        if (dropped > 0) _messages.tryEmit("$dropped 个文件已失效，已自动移除")
    }

    private fun cleanupStorage() {
        runCatching {
            if (!uploadDir.isDirectory) return@runCatching
            val referenced = repository.list()
                .filter { it.origin == Origin.VISITOR }
                .map { File(it.payload).name }
                .toHashSet()
            uploadDir.listFiles()?.forEach { file ->
                if (!referenced.contains(file.name)) file.delete()
            }
        }
    }

    private fun pushActivity(item: ActivityItem) {
        _activities.update { current ->
            val next = ArrayList<ActivityItem>(current.size + 1)
            next.add(item)
            next.addAll(current)
            if (next.size > 200) next.subList(0, 200) else next
        }
    }

    private fun nextId(): Long = ++activitySeq
}
