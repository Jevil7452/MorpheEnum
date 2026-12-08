package com.example.morpheenum.data.queue

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
enum class QueueStatus { PENDING, OPENED, SKIPPED }

@Serializable
data class QueueItem(
    val repo: String,
    val source: String,
    val deepLink: String,
    val status: QueueStatus = QueueStatus.PENDING,
)

@Serializable
data class AddQueue(val items: List<QueueItem>) {
    /** Index of the first pending item, or -1 when everything is done. */
    val nextIndex: Int get() = items.indexOfFirst { it.status == QueueStatus.PENDING }
    val isFinished: Boolean get() = nextIndex == -1
    val handledCount: Int get() = items.count { it.status != QueueStatus.PENDING }

    fun withStatus(index: Int, status: QueueStatus): AddQueue =
        copy(items = items.mapIndexed { i, item -> if (i == index) item.copy(status = status) else item })
}

/** Persists the add queue so a process death mid-queue resumes where it stopped. */
class QueueStore(private val filesDir: File) {
    private val file get() = File(filesDir, "add_queue.json")
    private val json = Json { ignoreUnknownKeys = true }

    /** FIFO lock: writes land in the order they were requested. */
    private val mutex = Mutex()

    suspend fun load(): AddQueue? = mutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching { json.decodeFromString(AddQueue.serializer(), file.readText()) }.getOrNull()
        }
    }

    suspend fun save(queue: AddQueue) = mutex.withLock {
        withContext(Dispatchers.IO) { file.writeText(json.encodeToString(AddQueue.serializer(), queue)) }
    }

    suspend fun clear() = mutex.withLock {
        withContext(Dispatchers.IO) { file.delete(); Unit }
    }
}
