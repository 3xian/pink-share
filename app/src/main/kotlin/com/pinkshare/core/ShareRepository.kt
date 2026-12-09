package com.pinkshare.core

import com.pinkshare.model.SharedFile

interface FileRegistry {
    fun list(): List<SharedFile>
    fun find(id: String): SharedFile?
    fun add(file: SharedFile)
    fun remove(id: String): SharedFile?
    fun recordDownload(id: String)
    fun clear()
}

interface RegistryStore {
    fun load(): List<SharedFile>
    fun save(files: List<SharedFile>)
}

object NoopRegistryStore : RegistryStore {
    override fun load(): List<SharedFile> = emptyList()
    override fun save(files: List<SharedFile>) = Unit
}

class ShareRepository(private val store: RegistryStore = NoopRegistryStore) : FileRegistry {

    fun interface Listener {
        fun onChanged()
    }

    private val lock = Any()
    private val files = ArrayList<SharedFile>()
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<Listener>()

    init {
        synchronized(lock) { files.addAll(store.load()) }
    }

    override fun list(): List<SharedFile> = synchronized(lock) { ArrayList(files) }

    override fun find(id: String): SharedFile? = synchronized(lock) { files.firstOrNull { it.id == id } }

    override fun add(file: SharedFile) {
        synchronized(lock) {
            files.removeAll { it.id == file.id }
            files.add(0, file)
            persist()
        }
        notifyChanged()
    }

    override fun remove(id: String): SharedFile? {
        val removed = synchronized(lock) {
            val target = files.firstOrNull { it.id == id } ?: return null
            files.remove(target)
            persist()
            target
        }
        notifyChanged()
        return removed
    }

    override fun recordDownload(id: String) {
        synchronized(lock) {
            val index = files.indexOfFirst { it.id == id }
            if (index < 0) return
            files[index] = files[index].copy(downloads = files[index].downloads + 1)
            persist()
        }
        notifyChanged()
    }

    override fun clear() {
        synchronized(lock) {
            if (files.isEmpty()) return
            files.clear()
            persist()
        }
        notifyChanged()
    }

    fun addListener(listener: Listener) {
        listeners.add(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    private fun persist() {
        runCatching { store.save(ArrayList(files)) }
    }

    private fun notifyChanged() {
        listeners.forEach { runCatching { it.onChanged() } }
    }
}
