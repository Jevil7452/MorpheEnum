package com.example.morpheenum.data.catalog

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads `catalog.json`, caching the body and its ETag in [cacheDir] so an unchanged catalog
 * costs a `304` instead of 3+ MB. Falls back to the cached copy when the network fails.
 */
class CatalogRepository(private val cacheDir: File) {

    data class Result(val catalog: Catalog, val fromStaleCache: Boolean)

    private val bodyFile get() = File(cacheDir, "catalog.json")
    private val etagFile get() = File(cacheDir, "catalog.etag")

    suspend fun fetch(): Result = withContext(Dispatchers.IO) {
        val text = try {
            download()
        } catch (e: IOException) {
            if (bodyFile.exists()) {
                return@withContext Result(CatalogParser.parse(bodyFile.readText()), fromStaleCache = true)
            }
            throw e
        }
        Result(CatalogParser.parse(text), fromStaleCache = false)
    }

    private fun download(): String {
        val connection = URL(CATALOG_URL).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("Accept", "application/json")
            if (bodyFile.exists() && etagFile.exists()) {
                connection.setRequestProperty("If-None-Match", etagFile.readText())
            }
            return when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> bodyFile.readText()
                HttpURLConnection.HTTP_OK -> {
                    val text = connection.inputStream.bufferedReader().use { it.readText() }
                    cacheDir.mkdirs()
                    bodyFile.writeText(text)
                    val etag = connection.getHeaderField("ETag")
                    if (etag != null) etagFile.writeText(etag) else etagFile.delete()
                    text
                }
                else -> throw IOException("Catalog request failed: HTTP $code")
            }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val CATALOG_URL = "https://morphe-patches.software/data/catalog.json"
    }
}
