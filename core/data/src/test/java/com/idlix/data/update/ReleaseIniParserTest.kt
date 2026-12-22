package com.idlix.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseIniParserTest {

    private val sampleIni = """
        [TV]
        Version=1.0.5
        Link=https://github.com/Novantama/IDLIX-Player/releases/download/v1.0.5/IDLIX-TV-Modified.apk

        [Mobile]
        Version=1.0.2
        Link=https://github.com/Novantama/IDLIX-Player/releases/download/v1.0.2/IDLIX-Mobile-Modified.apk
    """.trimIndent()

    @Test
    fun `parse extracts TV section accurately`() {
        val result = ReleaseIniParser.parse(sampleIni, AppPlatform.TV)
        assertNotNull(result)
        assertEquals("1.0.5", result?.version)
        assertEquals(
            "https://github.com/Novantama/IDLIX-Player/releases/download/v1.0.5/IDLIX-TV-Modified.apk",
            result?.link
        )
    }

    @Test
    fun `parse extracts Mobile section accurately`() {
        val result = ReleaseIniParser.parse(sampleIni, AppPlatform.MOBILE)
        assertNotNull(result)
        assertEquals("1.0.2", result?.version)
        assertEquals(
            "https://github.com/Novantama/IDLIX-Player/releases/download/v1.0.2/IDLIX-Mobile-Modified.apk",
            result?.link
        )
    }

    @Test
    fun `parse handles comments whitespace and BOM`() {
        val messyIni = "\uFEFF" + """
            # Release configuration
            ; Generated file
            [tv]
            Version = "1.0.6"
            Link = https://example.com/tv.apk#download
        """.trimIndent()

        val result = ReleaseIniParser.parse(messyIni, AppPlatform.TV)
        assertNotNull(result)
        assertEquals("1.0.6", result?.version)
        assertEquals("https://example.com/tv.apk#download", result?.link)
        assertNull(ReleaseIniParser.parse(messyIni, AppPlatform.MOBILE))
    }

    @Test
    fun `isUpdateRequired returns true only when remote version is strictly higher`() {
        assertFalse(ReleaseIniParser.isUpdateRequired("1.0.5", "1.0.5"))
        assertFalse(ReleaseIniParser.isUpdateRequired("v1.0.5", "1.0.5"))
        assertTrue(ReleaseIniParser.isUpdateRequired("1.0.4", "1.0.5"))
        assertTrue(ReleaseIniParser.isUpdateRequired("1.0.1", "1.0.2"))
        assertTrue(ReleaseIniParser.isUpdateRequired("1.0.2", "1.0.5"))

        // Downgrade protection: current version is already higher than or equal to remote
        assertFalse(ReleaseIniParser.isUpdateRequired("1.0.5", "1.0.3"))
        assertFalse(ReleaseIniParser.isUpdateRequired("1.0.5", "1.0.4"))
        assertFalse(ReleaseIniParser.isUpdateRequired("1.0.6", "1.0.5"))
        assertFalse(ReleaseIniParser.isUpdateRequired("2.0.0", "1.0.5"))
    }

    @Test
    fun `parseUpstream extracts primary and deduplicated mirrors`() {
        val ini = "\uFEFF" + """
            # Config
            [TV]
            Version=2.0.0
            Link=https://example.com/tv.apk

            [Upstream]
            Primary = "https://z4.idlixku.com/"
            Mirrors = https://z3.idlixku.com, z4.idlixku.com; https://x9.newmirror.org/
        """.trimIndent()

        val upstream = ReleaseIniParser.parseUpstream(ini)
        assertNotNull(upstream)
        assertEquals("https://z4.idlixku.com", upstream?.primary)
        assertEquals(
            listOf(
                "https://z4.idlixku.com",
                "https://z3.idlixku.com",
                "https://x9.newmirror.org"
            ),
            upstream?.mirrors
        )

        // Existing TV section remains unaffected
        val tv = ReleaseIniParser.parse(ini, AppPlatform.TV)
        assertEquals("2.0.0", tv?.version)
    }

    @Test
    fun `parseUpstream returns null when section is missing or empty`() {
        assertNull(ReleaseIniParser.parseUpstream(sampleIni))
        assertNull(ReleaseIniParser.parseUpstream("[Upstream]\n# empty\n"))
    }
}

