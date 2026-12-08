package com.example.morpheenum.data.known

import java.net.URLDecoder

/**
 * Turns the different spellings of a patch source into one comparable key, `host:owner/repo`
 * in lower case (e.g. `github:alice/insta-patches`). Pure Kotlin so it is unit-testable.
 */
object SourceKeys {

    private val HOSTS = mapOf(
        "github.com" to "github",
        "www.github.com" to "github",
        "gitlab.com" to "gitlab",
        "codeberg.org" to "codeberg",
    )

    /** From a catalog deep link: `https://morphe.software/add-source?github=owner/repo`. */
    fun fromDeepLink(deepLink: String): String? {
        val query = deepLink.substringAfter('?', "").substringBefore('#')
        for (pair in query.split('&')) {
            val name = pair.substringBefore('=').lowercase()
            if (name !in HOSTS.values) continue
            val value = decode(pair.substringAfter('=', ""))
            return key(name, value.split('/'))
        }
        return null
    }

    /** From a `patch_bundles.source` value stored by Morphe Manager. Null if not a git host. */
    fun fromMorpheSource(source: String): String? {
        val trimmed = source.trim()
        if (trimmed.contains("add-source?")) return fromDeepLink(trimmed)

        val noScheme = trimmed.substringAfter("://")
        val host = noScheme.substringBefore('/').substringBefore('?').lowercase()
        val segments = noScheme.substringAfter('/', "").substringBefore('?').substringBefore('#')
            .split('/').filter { it.isNotEmpty() }

        return when (host) {
            "github.com", "www.github.com" -> key("github", segments)
            "api.github.com" -> if (segments.firstOrNull() == "repos") key("github", segments.drop(1)) else null
            "raw.githubusercontent.com" -> key("github", segments)
            "codeberg.org" ->
                if (segments.take(2) == listOf("api", "v1") && segments.getOrNull(2) == "repos") {
                    key("codeberg", segments.drop(3))
                } else {
                    key("codeberg", segments)
                }
            "gitlab.com" ->
                if (segments.take(3) == listOf("api", "v4", "projects") && segments.size > 3) {
                    // Project path is URL-encoded in one segment: group%2Fproject
                    key("gitlab", decode(segments[3]).split('/'), allowNested = true)
                } else {
                    // Nested groups are allowed; GitLab separates the project path from routes with "/-/".
                    key("gitlab", segments.takeWhile { it != "-" }, allowNested = true)
                }
            else -> null
        }
    }

    private fun key(host: String, segments: List<String>, allowNested: Boolean = false): String? {
        val parts = segments.filter { it.isNotEmpty() }
        if (parts.size < 2) return null
        val path = (if (allowNested) parts else parts.take(2)).joinToString("/").removeSuffix(".git")
        return "$host:${path.lowercase()}"
    }

    private fun decode(value: String): String = URLDecoder.decode(value, Charsets.UTF_8.name())
}
