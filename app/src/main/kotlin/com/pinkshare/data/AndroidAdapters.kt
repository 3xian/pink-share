package com.pinkshare.data

import android.content.ContentResolver
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.OpenableColumns
import com.pinkshare.core.PayloadOpener
import com.pinkshare.core.PayloadSizer
import com.pinkshare.core.RegistryStore
import com.pinkshare.core.StaticAssets
import com.pinkshare.model.SharedFile
import com.pinkshare.util.Mime
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream

class JsonRegistryStore(private val file: File) : RegistryStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun load(): List<SharedFile> = runCatching {
        if (!file.exists()) emptyList() else json.decodeFromString<List<SharedFile>>(file.readText())
    }.getOrElse { emptyList() }

    override fun save(files: List<SharedFile>) {
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(files))
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}

class AndroidPayloadOpener(private val resolver: ContentResolver) : PayloadOpener {
    override fun open(payload: String): InputStream? = runCatching {
        if (payload.startsWith("content://")) {
            resolver.openInputStream(Uri.parse(payload))
        } else {
            File(payload).takeIf { it.isFile }?.inputStream()
        }
    }.getOrNull()
}

class AndroidPayloadSizer(private val resolver: ContentResolver) : PayloadSizer {
    override fun lengthOf(file: SharedFile): Long {
        if (!file.payload.startsWith("content://")) {
            val disk = File(file.payload)
            return if (disk.isFile) disk.length() else file.size
        }
        val queried = querySize(Uri.parse(file.payload))
        return if (queried != null && queried >= 0) queried else file.size
    }

    private fun querySize(uri: Uri): Long? = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (index >= 0 && cursor.moveToFirst() && !cursor.isNull(index)) cursor.getLong(index) else null
        }
    }.getOrNull()
}

class AssetProvider(private val context: Context) : StaticAssets {
    override fun read(path: String): ByteArray? = runCatching {
        context.assets.open("web/$path").use { it.readBytes() }
    }.getOrNull()
}

class CellularInterfaces(private val context: Context) {

    @Suppress("DEPRECATION")
    fun names(): Set<String> = runCatching {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return emptySet()
        manager.allNetworks.mapNotNull { network ->
            val caps = manager.getNetworkCapabilities(network) ?: return@mapNotNull null
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return@mapNotNull null
            manager.getLinkProperties(network)?.interfaceName
        }.toSet()
    }.getOrDefault(emptySet())
}

data class LocalFileMeta(val name: String, val size: Long, val mime: String)

class LocalFileResolver(private val resolver: ContentResolver) {

    fun resolve(uri: Uri): LocalFileMeta? {
        var name: String? = null
        var size: Long = -1
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIndex >= 0 && !cursor.isNull(nameIndex)) name = cursor.getString(nameIndex)
                        if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
                    }
                }
        }
        val resolvedName = name ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: return null
        val mime = runCatching { resolver.getType(uri) }.getOrNull() ?: Mime.of(resolvedName)
        return LocalFileMeta(resolvedName, size, mime)
    }
}
