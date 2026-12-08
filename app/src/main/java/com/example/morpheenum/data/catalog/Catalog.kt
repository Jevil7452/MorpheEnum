package com.example.morpheenum.data.catalog

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The subset of morphe-patches.software's `catalog.json` this app uses. See docs/CATALOG.md.
 * Everything has a default so a missing optional field never fails the whole parse.
 */
@Serializable
data class Catalog(
    val bundles: List<Bundle> = emptyList(),
)

@Serializable
data class Bundle(
    /** "github", "gitlab" or "codeberg". */
    val source: String = "",
    /** "owner/repo". */
    val repo: String = "",
    val name: String? = null,
    val author: String? = null,
    /** Ready-made `https://morphe.software/add-source?<source>=<repo>` link. */
    val deepLink: String = "",
    /** Package names this bundle patches. Empty means a universal bundle. */
    val targetApps: List<String> = emptyList(),
    val patchCount: Int = 0,
    val stars: Int = 0,
    val updatedAt: Long = 0L,
    val repoDescription: String? = null,
)

object CatalogParser {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    /** Parses the catalog. Bundles without a [Bundle.deepLink] are dropped: they can't be added. */
    fun parse(text: String): Catalog {
        val catalog = json.decodeFromString(Catalog.serializer(), text)
        return catalog.copy(bundles = catalog.bundles.filter { it.deepLink.isNotBlank() })
    }
}
