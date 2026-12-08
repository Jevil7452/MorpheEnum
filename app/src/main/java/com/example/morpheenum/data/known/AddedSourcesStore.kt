package com.example.morpheenum.data.known

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class AddedSource(val key: String, val deepLink: String, val addedAt: Long)

@Serializable
private data class AddedSourcesFile(val sources: List<AddedSource> = emptyList())

/**
 * MorpheEnum's own record of every source it opened in Morphe. Used to hide those sources from
 * later scans when Morphe's database can't be read. "Opened" is recorded, not "accepted".
 */
class AddedSourcesStore(private val filesDir: File) {
    private val file get() = File(filesDir, "added_sources.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    suspend fun load(): List<AddedSource> = mutex.withLock { read() }

    suspend fun keys(): Set<String> = load().mapTo(HashSet()) { it.key }

    suspend fun add(deepLink: String) = mutex.withLock {
        val key = SourceKeys.fromDeepLink(deepLink) ?: return@withLock
        val current = read()
        if (current.any { it.key == key }) return@withLock
        write(current + AddedSource(key, deepLink, System.currentTimeMillis()))
    }

    suspend fun clear() = mutex.withLock { withContext(Dispatchers.IO) { file.delete(); Unit } }

    private suspend fun read(): List<AddedSource> = withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString(AddedSourcesFile.serializer(), file.readText()).sources }
            .getOrDefault(emptyList())
    }

    private suspend fun write(sources: List<AddedSource>) = withContext(Dispatchers.IO) {
        file.writeText(json.encodeToString(AddedSourcesFile.serializer(), AddedSourcesFile(sources)))
    }
}
