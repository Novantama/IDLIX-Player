package com.idlix.data

import com.idlix.data.api.UpstreamFailoverInterceptor
import com.idlix.data.api.UpstreamResolver
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class UpstreamResolverTest {

    @Test
    fun generateSiblingOriginsHandlesIdlixAndArbitraryNumberedDomains() {
        val idlixSiblings = UpstreamResolver.generateSiblingOrigins("https://z4.idlixku.com")
        assertTrue(idlixSiblings.contains("https://z5.idlixku.com"))
        assertTrue(idlixSiblings.contains("https://z3.idlixku.com"))
        assertTrue(idlixSiblings.contains("https://z1.idlixku.com"))
        assertTrue(idlixSiblings.contains("https://z6.idlixku.com"))
        assertTrue(idlixSiblings.contains("https://idlixku.com"))
        assertFalse(idlixSiblings.contains("https://z4.idlixku.com"))

        val randomSiblings = UpstreamResolver.generateSiblingOrigins("https://s2.randomtv.xyz")
        assertTrue(randomSiblings.contains("https://s3.randomtv.xyz"))
        assertTrue(randomSiblings.contains("https://s1.randomtv.xyz"))
        assertTrue(randomSiblings.contains("https://randomtv.xyz"))
        assertFalse(randomSiblings.contains("https://s2.randomtv.xyz"))
    }

    @Test
    fun hostClassificationFiltersBlockedAndPrivateHosts() {
        assertTrue(UpstreamResolver.isBlockedHost("internetpositif.id"))
        assertTrue(UpstreamResolver.isBlockedHost("trustpositif.kominfo.go.id"))
        assertFalse(UpstreamResolver.isBlockedHost("z4.idlixku.com"))

        assertTrue(UpstreamResolver.isLocalOrPrivateHost("localhost"))
        assertTrue(UpstreamResolver.isLocalOrPrivateHost("127.0.0.1"))
        assertTrue(UpstreamResolver.isLocalOrPrivateHost("192.168.1.50"))
        assertTrue(UpstreamResolver.isLocalOrPrivateHost("10.0.2.2"))
        assertTrue(UpstreamResolver.isLocalOrPrivateHost("172.16.0.10"))
        assertTrue(UpstreamResolver.isLocalOrPrivateHost("myserver.local"))
        assertTrue(UpstreamResolver.isLocalOrPrivateHost("intranet"))
        assertFalse(UpstreamResolver.isLocalOrPrivateHost("z4.idlixku.com"))
        assertFalse(UpstreamResolver.isLocalOrPrivateHost("172.32.0.1"))
    }

    @Test
    fun stage1ParallelRacePicksFastestMirrorAndCapturesRedirectToNewDomain() = runBlocking {
        val resolver = UpstreamResolver(
            probeOriginFn = { candidate ->
                when (candidate) {
                    "https://z4.idlixku.com" -> null
                    "https://z3.idlixku.com" -> {
                        delay(200)
                        "https://z3.idlixku.com"
                    }
                    "https://idlixku.com" -> {
                        delay(20)
                        "https://x9.brandnew.org"
                    }
                    else -> null
                }
            },
            fetchRemoteIniFn = { null },
            defaultCandidatesProvider = {
                listOf("https://z4.idlixku.com", "https://z3.idlixku.com", "https://idlixku.com")
            }
        )

        val winner = resolver.discoverWorkingUpstream(
            currentOrigin = "https://z4.idlixku.com",
            excludeOrigin = "https://z4.idlixku.com"
        )
        assertEquals("https://x9.brandnew.org/", winner)
    }

    @Test
    fun stage2RemoteIniFallbackDiscoversArbitraryNewDomain() = runBlocking {
        val savedMirrors = mutableListOf<String>()
        val resolver = UpstreamResolver(
            probeOriginFn = { candidate ->
                if (candidate == "https://a7.newrandom.net") "https://a7.newrandom.net" else null
            },
            fetchRemoteIniFn = {
                """
                [Upstream]
                Primary=https://a7.newrandom.net
                Mirrors=https://a7.newrandom.net,https://a8.newrandom.net
                """.trimIndent()
            },
            defaultCandidatesProvider = { listOf("https://z4.idlixku.com", "https://z3.idlixku.com") },
            saveCachedMirrorsFn = { savedMirrors.addAll(it) }
        )

        val winner = resolver.discoverWorkingUpstream(
            currentOrigin = "https://z4.idlixku.com",
            excludeOrigin = "https://z4.idlixku.com"
        )
        assertEquals("https://a7.newrandom.net/", winner)
        assertTrue(savedMirrors.contains("https://a7.newrandom.net"))
    }

    @Test
    fun singleFlightDeduplicatesConcurrentDiscoveryCalls() = runBlocking {
        val probeCalls = AtomicInteger(0)
        val resolver = UpstreamResolver(
            probeOriginFn = { candidate ->
                probeCalls.incrementAndGet()
                delay(120)
                if (candidate == "https://z3.idlixku.com") "https://z3.idlixku.com" else null
            },
            fetchRemoteIniFn = { null },
            defaultCandidatesProvider = { listOf("https://z3.idlixku.com") }
        )

        val results = (1..5).map {
            async { resolver.discoverWorkingUpstream(currentOrigin = "https://z4.idlixku.com", excludeOrigin = "https://z4.idlixku.com") }
        }.awaitAll()

        assertTrue(results.all { it == "https://z3.idlixku.com/" })
        // z3 + generated siblings of z4 probed once, not 5x
        assertTrue("Expected single-flight probe count <= 10, got ${probeCalls.get()}", probeCalls.get() <= 10)
    }

    @Test
    fun failureCooldownIsRespectedAndBypassedByForceRefresh() = runBlocking {
        var now = 1_000L
        val probeCalls = AtomicInteger(0)
        val resolver = UpstreamResolver(
            probeOriginFn = {
                probeCalls.incrementAndGet()
                null
            },
            fetchRemoteIniFn = { null },
            defaultCandidatesProvider = { listOf("https://z3.idlixku.com") },
            clockMs = { now },
            failureCooldownMs = 20_000L
        )

        assertNull(resolver.discoverWorkingUpstream(excludeOrigin = "https://z4.idlixku.com"))
        val callsAfterFirstFail = probeCalls.get()
        assertTrue(callsAfterFirstFail > 0)

        // Within cooldown window: returns immediately with no probes
        now += 5_000L
        assertNull(resolver.discoverWorkingUpstream(excludeOrigin = "https://z4.idlixku.com"))
        assertEquals(callsAfterFirstFail, probeCalls.get())

        // forceRefreshRemote = true bypasses cooldown
        assertNull(resolver.discoverWorkingUpstream(excludeOrigin = "https://z4.idlixku.com", forceRefreshRemote = true))
        assertTrue(probeCalls.get() > callsAfterFirstFail)
    }

    @Test
    fun interceptorPassesThroughJson4xxWithoutFailover() {
        for (status in listOf(401, 403, 404, 429)) {
            val discoveryCalls = AtomicInteger(0)
            val client = OkHttpClient.Builder()
                .addInterceptor(
                    UpstreamFailoverInterceptor(
                        isAutoUpstreamMode = { true },
                        currentBaseHost = { "z4.idlixku.com" },
                        discoverWorkingUpstream = {
                            discoveryCalls.incrementAndGet()
                            "https://z3.idlixku.com/"
                        },
                        onPromoteUpstream = {}
                    )
                )
                .addInterceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(status)
                        .message("Client Error")
                        .header("Content-Type", "application/json")
                        .body("""{"error":"err"}""".toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()

            val resp = client.newCall(Request.Builder().url("https://z4.idlixku.com/api/auth/me").build()).execute()
            assertEquals(status, resp.code)
            assertEquals(0, discoveryCalls.get())
            resp.close()
        }
    }

    @Test
    fun interceptorFailsOverOn502HtmlAndIOException() {
        val scenarios = listOf("502", "html", "io")
        for (scenario in scenarios) {
            var promoted: String? = null
            var retriedHeadersPresent = false
            val client = OkHttpClient.Builder()
                .addInterceptor(
                    UpstreamFailoverInterceptor(
                        isAutoUpstreamMode = { true },
                        currentBaseHost = { "z4.idlixku.com" },
                        discoverWorkingUpstream = { "https://z3.idlixku.com/" },
                        onPromoteUpstream = { promoted = it }
                    )
                )
                .addInterceptor { chain ->
                    val req = chain.request()
                    if (req.url.host == "z4.idlixku.com") {
                        when (scenario) {
                            "io" -> throw IOException("Connection reset")
                            "502" -> Response.Builder()
                                .request(req)
                                .protocol(Protocol.HTTP_1_1)
                                .code(502)
                                .message("Bad Gateway")
                                .body("bad".toResponseBody("text/plain".toMediaType()))
                                .build()
                            else -> Response.Builder()
                                .request(req)
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .header("Content-Type", "text/html; charset=utf-8")
                                .body("<html>blocked</html>".toResponseBody("text/html".toMediaType()))
                                .build()
                        }
                    } else {
                        retriedHeadersPresent = req.header("Origin") != null || req.header("Referer") != null
                        Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .header("Content-Type", "application/json")
                            .body("""{"data":[]}""".toResponseBody("application/json".toMediaType()))
                            .build()
                    }
                }
                .build()

            val request = Request.Builder()
                .url("https://z4.idlixku.com/api/movies?page=1")
                .header("Origin", "https://z4.idlixku.com")
                .header("Referer", "https://z4.idlixku.com/")
                .build()

            val resp = client.newCall(request).execute()
            assertEquals("scenario=$scenario", 200, resp.code)
            assertEquals("scenario=$scenario", "z3.idlixku.com", resp.request.url.host)
            assertEquals("scenario=$scenario", "https://z3.idlixku.com", promoted)
            assertFalse("Stale Origin/Referer should be stripped on scenario=$scenario", retriedHeadersPresent)
            resp.close()
        }
    }

    @Test
    fun interceptorBypassesNonApiAndLocalLockedMode() {
        val discoveryCalls = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor(
                UpstreamFailoverInterceptor(
                    isAutoUpstreamMode = { false },
                    currentBaseHost = { "192.168.1.50" },
                    discoverWorkingUpstream = {
                        discoveryCalls.incrementAndGet()
                        "https://z3.idlixku.com/"
                    },
                    onPromoteUpstream = {}
                )
            )
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(503)
                    .message("Down")
                    .body("down".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()

        val resp = client.newCall(Request.Builder().url("http://192.168.1.50:5376/api/movies").build()).execute()
        assertEquals(503, resp.code)
        assertEquals(0, discoveryCalls.get())
        resp.close()
    }

    @Test
    fun interceptorRetriesPostDirectlyWhenRedirectedInto404() {
        var promoted: String? = null
        val client = OkHttpClient.Builder()
            .addInterceptor(
                UpstreamFailoverInterceptor(
                    isAutoUpstreamMode = { true },
                    currentBaseHost = { "z2.idlixku.com" },
                    discoverWorkingUpstream = { null },
                    onPromoteUpstream = { promoted = it }
                )
            )
            .addInterceptor { chain ->
                val req = chain.request()
                if (req.url.host == "z2.idlixku.com") {
                    val redirectedReq = req.newBuilder()
                        .url("https://z4.idlixku.com/api/auth/login")
                        .get()
                        .build()
                    Response.Builder()
                        .request(redirectedReq)
                        .protocol(Protocol.HTTP_1_1)
                        .code(404)
                        .message("Not Found")
                        .body("{}".toResponseBody("application/json".toMediaType()))
                        .build()
                } else {
                    assertEquals("POST", req.method)
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("Content-Type", "application/json")
                        .body("""{"user":null}""".toResponseBody("application/json".toMediaType()))
                        .build()
                }
            }
            .build()

        val req = Request.Builder()
            .url("https://z2.idlixku.com/api/auth/login")
            .post("{}".toRequestBody("application/json".toMediaType()))
            .build()
        val resp = client.newCall(req).execute()
        assertEquals(200, resp.code)
        assertEquals("https://z4.idlixku.com", promoted)
        assertEquals("z4.idlixku.com", resp.request.url.host)
        resp.close()
    }
}
