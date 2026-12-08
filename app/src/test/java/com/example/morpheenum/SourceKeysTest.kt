package com.example.morpheenum

import com.example.morpheenum.data.known.SourceKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SourceKeysTest {

    @Test
    fun `deep links for each host`() {
        assertEquals("github:sysadmindoc/hushgram", SourceKeys.fromDeepLink("https://morphe.software/add-source?github=SysAdminDoc/HushGram"))
        assertEquals("gitlab:early.egg3707/ee-morphe-patches", SourceKeys.fromDeepLink("https://morphe.software/add-source?gitlab=early.egg3707/ee-morphe-patches"))
        assertEquals("codeberg:blazeftl/ftl-patches", SourceKeys.fromDeepLink("https://morphe.software/add-source?codeberg=BlazeFTL/FTL-Patches"))
    }

    @Test
    fun `encoded slash in deep link, as the web page redirects with`() {
        assertEquals("github:bearinmindcat/morphe-patches", SourceKeys.fromDeepLink("https://morphe.software/add-source?github=bearinmindcat%2Fmorphe-patches"))
    }

    @Test
    fun `deep link without a known host parameter`() {
        assertNull(SourceKeys.fromDeepLink("https://morphe.software/add-source?foo=a/b"))
        assertNull(SourceKeys.fromDeepLink("https://morphe.software/"))
    }

    @Test
    fun `morphe source urls match the deep link key`() {
        val expected = "github:sysadmindoc/hushgram"
        listOf(
            "https://github.com/SysAdminDoc/HushGram",
            "https://github.com/SysAdminDoc/HushGram/",
            "https://github.com/SysAdminDoc/HushGram.git",
            "https://github.com/SysAdminDoc/HushGram/releases/latest",
            "https://api.github.com/repos/SysAdminDoc/HushGram/releases",
            "https://raw.githubusercontent.com/SysAdminDoc/HushGram/main/patches-bundle.json",
            "github.com/SysAdminDoc/HushGram",
            "https://morphe.software/add-source?github=SysAdminDoc/HushGram",
        ).forEach { assertEquals(it, expected, SourceKeys.fromMorpheSource(it)) }
    }

    @Test
    fun `gitlab and codeberg sources`() {
        assertEquals("gitlab:early.egg3707/ee-morphe-patches", SourceKeys.fromMorpheSource("https://gitlab.com/early.egg3707/ee-morphe-patches/-/releases"))
        assertEquals("gitlab:early.egg3707/ee-morphe-patches", SourceKeys.fromMorpheSource("https://gitlab.com/api/v4/projects/early.egg3707%2Fee-morphe-patches/releases"))
        assertEquals("codeberg:blazeftl/ftl-patches", SourceKeys.fromMorpheSource("https://codeberg.org/BlazeFTL/FTL-Patches"))
        assertEquals("codeberg:blazeftl/ftl-patches", SourceKeys.fromMorpheSource("https://codeberg.org/api/v1/repos/BlazeFTL/FTL-Patches/releases"))
    }

    @Test
    fun `non git sources give no key`() {
        assertNull(SourceKeys.fromMorpheSource("https://api.morphe.software/v2"))
        assertNull(SourceKeys.fromMorpheSource("/storage/emulated/0/patches.mpp"))
        assertNull(SourceKeys.fromMorpheSource("https://github.com/OnlyOwner"))
    }
}
