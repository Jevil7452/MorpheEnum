package com.example.morpheenum.data.catalog

/** A patch source that targets at least one installed app. */
data class MatchedSource(
    val bundle: Bundle,
    /** Installed package names this source patches, sorted. Empty for a universal source. */
    val matchedPackages: List<String>,
) {
    val deepLink: String get() = bundle.deepLink
}

/** Pure matching logic: installed package names x catalog -> de-duplicated patch sources. */
object PatchSourceMatcher {

    fun match(
        catalog: Catalog,
        installedPackages: Collection<String>,
        includeUniversal: Boolean = false,
    ): List<MatchedSource> {
        val installed = installedPackages.toHashSet()
        val byLink = LinkedHashMap<String, MatchedSource>()

        for (bundle in catalog.bundles) {
            val matched = if (bundle.targetApps.isEmpty()) {
                if (!includeUniversal) continue
                emptyList()
            } else {
                val hits = bundle.targetApps.filter { it in installed }.distinct().sorted()
                if (hits.isEmpty()) continue
                hits
            }
            val existing = byLink[bundle.deepLink]
            byLink[bundle.deepLink] = if (existing == null) {
                MatchedSource(bundle, matched)
            } else {
                existing.copy(matchedPackages = (existing.matchedPackages + matched).distinct().sorted())
            }
        }

        return byLink.values.sortedWith(
            compareByDescending<MatchedSource> { it.matchedPackages.size }
                .thenByDescending { it.bundle.stars }
                .thenBy { it.bundle.repo.lowercase() }
        )
    }
}
