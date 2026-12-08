package com.example.morpheenum

import com.example.morpheenum.data.catalog.Bundle
import com.example.morpheenum.data.catalog.Catalog
import com.example.morpheenum.data.catalog.CatalogParser
import com.example.morpheenum.data.catalog.PatchSourceMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PatchSourceMatcherTest {

    private val catalog: Catalog = CatalogParser.parse(
        javaClass.classLoader!!.getResource("catalog-fixture.json")!!.readText()
    )

    @Test
    fun `parser ignores unknown fields, coerces nulls and drops bundles without a link`() {
        assertEquals(5, catalog.bundles.size)
        assertTrue(catalog.bundles.none { it.repo == "frank/no-link" })
        assertEquals(0, catalog.bundles.single { it.repo == "dave/messenger" }.stars)
    }

    @Test
    fun `matches every bundle targeting an installed package`() {
        val result = PatchSourceMatcher.match(catalog, listOf("com.instagram.android", "com.facebook.orca"))

        assertEquals(
            listOf("bob/social", "alice/insta-patches", "dave/messenger"),
            result.map { it.bundle.repo },
        )
        assertEquals(
            listOf("com.facebook.orca", "com.instagram.android"),
            result.first().matchedPackages,
        )
    }

    @Test
    fun `keeps the deep link as given for non-GitHub hosts`() {
        val result = PatchSourceMatcher.match(catalog, listOf("com.google.android.apps.maps", "com.facebook.orca"))

        assertEquals(
            setOf(
                "https://morphe.software/add-source?gitlab=carol/maps",
                "https://morphe.software/add-source?codeberg=dave/messenger",
                "https://morphe.software/add-source?github=bob/social",
            ),
            result.map { it.deepLink }.toSet(),
        )
    }

    @Test
    fun `universal bundles are excluded by default and included on request`() {
        val installed = listOf("com.instagram.android")
        assertTrue(PatchSourceMatcher.match(catalog, installed).none { it.bundle.repo == "erin/universal" })

        val universal = PatchSourceMatcher.match(catalog, installed, includeUniversal = true)
            .single { it.bundle.repo == "erin/universal" }
        assertTrue(universal.matchedPackages.isEmpty())
    }

    @Test
    fun `no installed matches gives an empty list`() {
        assertTrue(PatchSourceMatcher.match(catalog, listOf("org.example.nothing")).isEmpty())
    }

    @Test
    fun `duplicate deep links are merged`() {
        val link = "https://morphe.software/add-source?github=x/y"
        val dup = Catalog(
            listOf(
                Bundle(repo = "x/y", deepLink = link, targetApps = listOf("a")),
                Bundle(repo = "x/y", deepLink = link, targetApps = listOf("b")),
            )
        )
        val result = PatchSourceMatcher.match(dup, listOf("a", "b"))
        assertEquals(1, result.size)
        assertEquals(listOf("a", "b"), result.single().matchedPackages)
    }
}
