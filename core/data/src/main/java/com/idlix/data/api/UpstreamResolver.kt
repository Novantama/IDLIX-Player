package com.idlix.data.api

import com.idlix.data.update.ReleaseIniParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

internal object UpstreamRetryTag

internal class UpstreamFailoverInterceptor(
    private val isAutoUpstreamMode: () -> Boolean,
    private val currentBaseHost: () -> String?,
    private val discoverWorkingUpstream: (excludeOrigin: String) -> String?,
    private val onPromoteUpstream: (String) -> Unit
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val reqHost = request.url.host
        val reqPath = request.url.encodedPath
        val baseHost = currentBaseHost()

        val shouldIntercept = isAutoUpstreamMode() &&
            reqPath.startsWith("/api/") &&
            baseHost != null &&
            reqHost.equals(baseHost, ignoreCase = true) &&
            request.tag(UpstreamRetryTag::class.java) == null &&
            request.body?.isOneShot() != true

        if (!shouldIntercept) {
            return chain.proceed(request)
        }

        val reqOrigin = UpstreamResolver.originOf(request.url)

        val response = try {
            chain.proceed(request)
        } catch (e: IOException) {
            if (chain.call().isCanceled()) {
                throw e
            }
            val newOrigin = discoverWorkingUpstream(reqOrigin)
            val normalizedNew = newOrigin?.let { UpstreamResolver.normalizeOrigin(it) }
            if (normalizedNew != null && !normalizedNew.equals(reqOrigin, ignoreCase = true)) {
                onPromoteUpstream(normalizedNew)
                val rebuilt = rebuildRequestForOrigin(request, normalizedNew)
                if (rebuilt != null) {
                    return chain.proceed(rebuilt)
                }
            }
            throw e
        }

        val finalUrl = response.request.url
        val finalHost = finalUrl.host
        val contentType = response.header("Content-Type")
        val isHtml = UpstreamResolver.isHtmlContentType(contentType)

        if (response.isSuccessful && !isHtml) {
            if (!finalHost.equals(reqHost, ignoreCase = true) &&
                !UpstreamResolver.isBlockedHost(finalHost) &&
                !UpstreamResolver.isLocalOrPrivateHost(finalHost)
            ) {
                onPromoteUpstream(UpstreamResolver.originOf(finalUrl))
            }
            return response
        }

        // If a legacy mirror 301-redirected POST/PUT/DELETE->GET into 404/405 on the new host,
        // promote the redirected origin and replay the original request method directly.
        if (request.method != "GET" &&
            (response.code == 404 || response.code == 405) &&
            !finalHost.equals(reqHost, ignoreCase = true) &&
            !UpstreamResolver.isBlockedHost(finalHost) &&
            !UpstreamResolver.isLocalOrPrivateHost(finalHost)
        ) {
            val redirectedOrigin = UpstreamResolver.originOf(finalUrl)
            response.close()
            onPromoteUpstream(redirectedOrigin)
            val rebuilt = rebuildRequestForOrigin(request, redirectedOrigin)
            if (rebuilt != null) {
                return chain.proceed(rebuilt)
            }
        }

        // Never fail over on JSON 4xx client/auth/limit errors.
        val isDeadUpstream = response.code in 500..599 || isHtml
        if (isDeadUpstream) {
            val newOrigin = discoverWorkingUpstream(reqOrigin)
            val normalizedNew = newOrigin?.let { UpstreamResolver.normalizeOrigin(it) }
            if (normalizedNew != null && !normalizedNew.equals(reqOrigin, ignoreCase = true)) {
                response.close()
                onPromoteUpstream(normalizedNew)
                val rebuilt = rebuildRequestForOrigin(request, normalizedNew)
                if (rebuilt != null) {
                    return chain.proceed(rebuilt)
                }
            }
        }

        return response
    }

    private fun rebuildRequestForOrigin(request: okhttp3.Request, targetOrigin: String): okhttp3.Request? {
        val targetHttpUrl = targetOrigin.toHttpUrlOrNull() ?: return null
        val newUrl = request.url.newBuilder()
            .scheme(targetHttpUrl.scheme)
            .host(targetHttpUrl.host)
            .port(targetHttpUrl.port)
            .build()

        return request.newBuilder()
            .url(newUrl)
            .removeHeader("Origin")
            .removeHeader("Referer")
            .tag(UpstreamRetryTag::class.java, UpstreamRetryTag)
            .build()
    }
}

class UpstreamResolver(
    private val probeOriginFn: suspend (String) -> String?,
    private val fetchRemoteIniFn: suspend () -> String?,
    private val defaultCandidatesProvider: () -> List<String> = { DEFAULT_UPSTREAM_CANDIDATES },
    private val readCachedMirrorsFn: () -> List<String> = { emptyList() },
    private val saveCachedMirrorsFn: (List<String>) -> Unit = {},
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val failureCooldownMs: Long = 20_000L,
    private val remoteTtlMs: Long = 30 * 60 * 1000L,
    private val stageTimeoutMs: Long = 5_500L
) {
    private val lock = Any()

    @Volatile
    private var inMemoryRemoteMirrors: List<String> = emptyList()

    @Volatile
    private var lastRemoteFetchMs: Long = 0L

    @Volatile
    private var lastFailedAtMs: Long = 0L

    @Volatile
    private var activeDiscovery: CompletableDeferred<String?>? = null

    fun ingestRemoteIni(iniContent: String): List<String> {
        val parsed = ReleaseIniParser.parseUpstream(iniContent) ?: return emptyList()
        val normalized = parsed.mirrors.mapNotNull { normalizeOrigin(it) }.filter {
            val host = it.toHttpUrlOrNull()?.host.orEmpty()
            host.isNotBlank() && !isBlockedHost(host) && !isLocalOrPrivateHost(host)
        }.distinct()

        if (normalized.isNotEmpty()) {
            synchronized(lock) {
                inMemoryRemoteMirrors = normalized
                lastRemoteFetchMs = clockMs()
            }
            try {
                saveCachedMirrorsFn(normalized)
            } catch (_: Exception) {}
        }
        return normalized
    }

    fun buildCandidateOrigins(
        currentOrigin: String? = null,
        excludeOrigin: String? = null,
        extraOrigins: List<String> = emptyList()
    ): List<String> {
        val excludedNormalized = excludeOrigin?.let { normalizeOrigin(it) }
        val candidates = LinkedHashSet<String>()

        fun addIfValid(raw: String?) {
            val norm = raw?.let { normalizeOrigin(it) } ?: return
            if (excludedNormalized != null && norm.equals(excludedNormalized, ignoreCase = true)) {
                return
            }
            val host = norm.toHttpUrlOrNull()?.host ?: return
            if (isBlockedHost(host) || isLocalOrPrivateHost(host)) return
            candidates.add(norm)
        }

        extraOrigins.forEach { addIfValid(it) }

        val remoteList = synchronized(lock) { inMemoryRemoteMirrors }
        remoteList.forEach { addIfValid(it) }

        val persisted = try {
            readCachedMirrorsFn()
        } catch (_: Exception) {
            emptyList()
        }
        persisted.forEach { addIfValid(it) }

        val currentNorm = currentOrigin?.let { normalizeOrigin(it) }
        addIfValid(currentNorm)

        defaultCandidatesProvider().forEach { addIfValid(it) }

        // Generate sibling origins (e.g., z4 -> z5, z3, z1..z6, apex) from currentOrigin and primary remote mirror.
        val primaryRemote = remoteList.firstOrNull() ?: persisted.firstOrNull()
        val siblingSeeds = listOfNotNull(currentNorm, primaryRemote).distinct()
        for (seed in siblingSeeds) {
            generateSiblingOrigins(seed).forEach { addIfValid(it) }
        }

        return candidates.toList()
    }

    suspend fun discoverWorkingUpstream(
        currentOrigin: String? = null,
        excludeOrigin: String? = null,
        forceRefreshRemote: Boolean = false
    ): String? {
        val isOwner: Boolean
        val deferred: CompletableDeferred<String?>

        synchronized(lock) {
            val existing = activeDiscovery
            if (existing != null && !existing.isCompleted) {
                isOwner = false
                deferred = existing
            } else {
                val now = clockMs()
                if (!forceRefreshRemote && lastFailedAtMs > 0L && (now - lastFailedAtMs) < failureCooldownMs) {
                    return null
                }
                isOwner = true
                deferred = CompletableDeferred()
                activeDiscovery = deferred
            }
        }

        if (!isOwner) {
            return try {
                deferred.await()
            } catch (e: CancellationException) {
                throw e
            }
        }

        return try {
            val result = executeDiscovery(currentOrigin, excludeOrigin, forceRefreshRemote)
            synchronized(lock) {
                if (result != null) {
                    lastFailedAtMs = 0L
                } else {
                    lastFailedAtMs = clockMs()
                }
                if (activeDiscovery === deferred) {
                    activeDiscovery = null
                }
            }
            deferred.complete(result)
            result
        } catch (e: CancellationException) {
            synchronized(lock) {
                if (activeDiscovery === deferred) {
                    activeDiscovery = null
                }
            }
            deferred.complete(null)
            throw e
        } catch (_: Throwable) {
            synchronized(lock) {
                lastFailedAtMs = clockMs()
                if (activeDiscovery === deferred) {
                    activeDiscovery = null
                }
            }
            deferred.complete(null)
            null
        }
    }

    private suspend fun executeDiscovery(
        currentOrigin: String?,
        excludeOrigin: String?,
        forceRefreshRemote: Boolean
    ): String? = coroutineScope {
        val shouldFetchRemote = synchronized(lock) {
            forceRefreshRemote || lastRemoteFetchMs == 0L || (clockMs() - lastRemoteFetchMs) >= remoteTtlMs
        }

        val remoteFetchDeferred: kotlinx.coroutines.Deferred<List<String>>? = if (shouldFetchRemote) {
            async(Dispatchers.IO) {
                try {
                    val ini = fetchRemoteIniFn()
                    if (!ini.isNullOrBlank()) ingestRemoteIni(ini) else emptyList<String>()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList<String>()
                }
            }
        } else {
            null
        }

        val stage1Candidates = buildCandidateOrigins(
            currentOrigin = currentOrigin,
            excludeOrigin = excludeOrigin
        )
        val stage1Winner = raceCandidates(stage1Candidates, stageTimeoutMs)
        if (stage1Winner != null) {
            remoteFetchDeferred?.cancel()
            return@coroutineScope formatTrailingSlash(stage1Winner)
        }

        val fetchedRemoteMirrors = if (remoteFetchDeferred != null) {
            withTimeoutOrNull(stageTimeoutMs) {
                remoteFetchDeferred.await()
            }.orEmpty()
        } else {
            emptyList()
        }

        if (fetchedRemoteMirrors.isNotEmpty()) {
            val excludedNorm = excludeOrigin?.let { normalizeOrigin(it) }
            val stage1Set = stage1Candidates.map { it.lowercase() }.toSet()
            val stage2Set = LinkedHashSet<String>()

            fun addIfNew(raw: String) {
                val norm = normalizeOrigin(raw) ?: return
                if (excludedNorm != null && norm.equals(excludedNorm, ignoreCase = true)) return
                if (norm.lowercase() in stage1Set) return
                val host = norm.toHttpUrlOrNull()?.host ?: return
                if (isBlockedHost(host) || isLocalOrPrivateHost(host)) return
                stage2Set.add(norm)
            }

            for (mirror in fetchedRemoteMirrors) {
                addIfNew(mirror)
                generateSiblingOrigins(mirror).forEach { addIfNew(it) }
            }

            if (stage2Set.isNotEmpty()) {
                val stage2Winner = raceCandidates(stage2Set.toList(), stageTimeoutMs)
                if (stage2Winner != null) {
                    return@coroutineScope formatTrailingSlash(stage2Winner)
                }
            }
        }

        null
    }

    private suspend fun raceCandidates(candidates: List<String>, timeoutMs: Long): String? {
        if (candidates.isEmpty()) return null
        return withTimeoutOrNull(timeoutMs) {
            coroutineScope {
                val winner = CompletableDeferred<String?>()
                val jobs = candidates.map { candidate ->
                    launch(Dispatchers.IO) {
                        if (winner.isCompleted) return@launch
                        val resolved = try {
                            probeOriginFn(candidate)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                        val normResolved = resolved?.let { normalizeOrigin(it) }
                        if (normResolved != null) {
                            val host = normResolved.toHttpUrlOrNull()?.host.orEmpty()
                            if (host.isNotBlank() && !isBlockedHost(host) && !isLocalOrPrivateHost(host)) {
                                winner.complete(normResolved)
                            }
                        }
                    }
                }
                val watcher = launch {
                    jobs.forEach { it.join() }
                    if (!winner.isCompleted) {
                        winner.complete(null)
                    }
                }
                val result = winner.await()
                jobs.forEach { it.cancel() }
                watcher.cancel()
                result
            }
        }
    }

    fun discoverWorkingUpstreamBlocking(
        currentOrigin: String? = null,
        excludeOrigin: String? = null
    ): String? {
        return try {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(stageTimeoutMs * 2 + 1_000L) {
                    discoverWorkingUpstream(
                        currentOrigin = currentOrigin,
                        excludeOrigin = excludeOrigin,
                        forceRefreshRemote = false
                    )
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun warmUpRemoteConfigAsync(scope: CoroutineScope) {
        val isStale = synchronized(lock) {
            lastRemoteFetchMs == 0L || (clockMs() - lastRemoteFetchMs) >= remoteTtlMs
        }
        if (!isStale) return
        scope.launch(Dispatchers.IO) {
            try {
                val ini = fetchRemoteIniFn()
                if (!ini.isNullOrBlank()) {
                    ingestRemoteIni(ini)
                }
            } catch (_: Exception) {}
        }
    }

    companion object {
        val DEFAULT_UPSTREAM_CANDIDATES: List<String> = listOf(
            "https://z4.idlixku.com",
            "https://z3.idlixku.com",
            "https://z5.idlixku.com",
            "https://z2.idlixku.com",
            "https://z6.idlixku.com",
            "https://z1.idlixku.com",
            "https://idlixku.com"
        )

        val BLOCK_KEYWORDS: List<String> = listOf(
            "internet-positif",
            "internetpositif",
            "trustpositif",
            "kominfo",
            "nawala",
            "uzone",
            "blockpage",
            "lamanlabuh",
            "mercusuar",
            "positif.telkomsel",
            "aduankonten"
        )

        private val NUMBERED_HOST_REGEX = Regex("^([a-z]+)(\\d+)\\.(.+)$", RegexOption.IGNORE_CASE)

        fun originOf(url: okhttp3.HttpUrl): String {
            val defaultPort = if (url.scheme == "https") 443 else 80
            val portSuffix = if (url.port != defaultPort) ":${url.port}" else ""
            return "${url.scheme}://${url.host}$portSuffix"
        }

        fun normalizeOrigin(rawUrl: String): String? {
            val trimmed = rawUrl.trim()
            if (trimmed.isBlank()) return null
            val withScheme = if (!trimmed.contains("://")) "https://$trimmed" else trimmed
            val httpUrl = withScheme.toHttpUrlOrNull() ?: return null
            return originOf(httpUrl)
        }

        private fun formatTrailingSlash(origin: String): String {
            return if (origin.endsWith("/")) origin else "$origin/"
        }

        fun isBlockedHost(host: String): Boolean {
            val lower = host.lowercase()
            return BLOCK_KEYWORDS.any { lower.contains(it) }
        }

        fun isLocalOrPrivateHost(host: String): Boolean {
            val lower = host.trim().lowercase().removePrefix("[").removeSuffix("]")
            if (lower.isBlank()) return false
            if (lower == "localhost" || lower == "::1" || lower == "0.0.0.0") return true
            if (lower.endsWith(".local") || lower.endsWith(".lan") || lower.endsWith(".home")) return true
            if (!lower.contains(".") && !lower.contains(":")) return true

            val parts = lower.split(".")
            if (parts.size == 4 && parts.all { p -> p.toIntOrNull() in 0..255 }) {
                val first = parts[0].toInt()
                val second = parts[1].toInt()
                if (first == 127) return true
                if (first == 10) return true
                if (first == 192 && second == 168) return true
                if (first == 169 && second == 254) return true
                if (first == 172 && second in 16..31) return true
            }
            return false
        }

        fun generateSiblingOrigins(origin: String): List<String> {
            val httpUrl = normalizeOrigin(origin)?.toHttpUrlOrNull() ?: return emptyList()
            val match = NUMBERED_HOST_REGEX.matchEntire(httpUrl.host) ?: return emptyList()
            val prefix = match.groupValues[1]
            val currentNum = match.groupValues[2].toIntOrNull() ?: return emptyList()
            val rootDomain = match.groupValues[3]
            val defaultPort = if (httpUrl.scheme == "https") 443 else 80
            val portSuffix = if (httpUrl.port != defaultPort) ":${httpUrl.port}" else ""

            val result = LinkedHashSet<String>()
            val nums = LinkedHashSet<Int>()
            nums.add(currentNum + 1)
            if (currentNum - 1 >= 1) nums.add(currentNum - 1)
            for (n in 1..6) nums.add(n)
            nums.remove(currentNum)

            for (n in nums) {
                result.add("${httpUrl.scheme}://$prefix$n.$rootDomain$portSuffix")
            }
            result.add("${httpUrl.scheme}://$rootDomain$portSuffix")
            return result.toList()
        }

        fun isHtmlContentType(contentType: String?): Boolean {
            return contentType?.contains("text/html", ignoreCase = true) == true
        }
    }
}
