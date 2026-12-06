package com.idlix.tv

import com.idlix.tv.channel.TvDeepLink
import com.idlix.tv.channel.TvDeepLinkTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvDeepLinkTest {

    @Test
    fun parseRaw_handlesTopLevelRoutes() {
        assertEquals(TvDeepLinkTarget.Home, TvDeepLink.parseRaw("idlix://tv/home"))
        assertEquals(TvDeepLinkTarget.Movies, TvDeepLink.parseRaw("idlix://tv/movies"))
        assertEquals(TvDeepLinkTarget.Series, TvDeepLink.parseRaw("idlix://tv/series"))
        assertEquals(TvDeepLinkTarget.ContinueWatching, TvDeepLink.parseRaw("idlix://tv/continue_watching"))
    }

    @Test
    fun parseRaw_handlesDetailLinks() {
        val movieTarget = TvDeepLink.parseRaw("idlix://tv/detail?type=movie&slug=inception-2010")
        assertEquals(TvDeepLinkTarget.Detail("movie", "inception-2010"), movieTarget)

        val seriesTarget = TvDeepLink.parseRaw("idlix://tv/detail?type=tv_series&slug=breaking-bad")
        assertEquals(TvDeepLinkTarget.Detail("tv_series", "breaking-bad"), seriesTarget)
    }

    @Test
    fun parseRaw_handlesPlayLinksWithEpisodeMetadata() {
        val target = TvDeepLink.parseRaw(
            "idlix://tv/play?type=episode&id=ep123&title=Show+Name&poster=%2Fabc.jpg&backdrop=%2Fbg.jpg&slug=show-name&season=2&episode=5"
        )
        assertTrue(target is TvDeepLinkTarget.Play)
        val play = target as TvDeepLinkTarget.Play
        assertEquals("episode", play.contentType)
        assertEquals("ep123", play.contentId)
        assertEquals("Show Name", play.title)
        assertEquals("/abc.jpg", play.poster)
        assertEquals("/bg.jpg", play.backdrop)
        assertEquals("show-name", play.slug)
        assertEquals(2, play.season)
        assertEquals(5, play.episode)
    }

    @Test
    fun parseRaw_rejectsInvalidOrIncompleteLinks() {
        assertNull(TvDeepLink.parseRaw(null))
        assertNull(TvDeepLink.parseRaw(""))
        assertNull(TvDeepLink.parseRaw("https://example.com/detail?slug=abc"))
        assertNull(TvDeepLink.parseRaw("idlix://other/home"))
        assertNull(TvDeepLink.parseRaw("idlix://tv/detail?type=movie"))
        assertNull(TvDeepLink.parseRaw("idlix://tv/play?type=movie"))
    }
}
