import fs from 'node:fs';
import path from 'node:path';
import { execFile } from 'node:child_process';
import { Readable } from 'node:stream';
import { fileURLToPath } from 'node:url';
import { promisify } from 'node:util';
import zlib from 'node:zlib';
import { FastifyInstance, FastifyPluginAsync } from 'fastify';
import { IdlixScraperEngine } from '../engine/IdlixScraperEngine.js';
import { globalCache } from '../services/CacheService.js';
import {
  DEFAULT_DOH_PROVIDER,
  DohProvider,
  VALID_DOH_PROVIDERS,
  getDohProvider,
  getSubdlApiKey,
  getSubdlKeyInfo,
  resolveHostViaDoh,
  setDohProvider,
  setSubdlApiKey,
} from '../services/RuntimeConfig.js';

const execFileAsync = promisify(execFile);

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

export const apiRoutes: FastifyPluginAsync = async (fastify: FastifyInstance) => {
  const engine = IdlixScraperEngine.getInstance();

  const browserProxyHosts = new Map<string, number>();
  const BROWSER_PROXY_HOST_TTL_MS = 10 * 60 * 1000;

  const getUrlHost = (urlStr: string): string => {
    try {
      return new URL(urlStr).host.toLowerCase();
    } catch (_) {
      return '';
    }
  };

  const shouldPreferBrowserProxy = (urlStr: string): boolean => {
    const host = getUrlHost(urlStr);
    if (!host) return false;
    const expiry = browserProxyHosts.get(host);
    if (!expiry) return false;
    if (Date.now() > expiry) {
      browserProxyHosts.delete(host);
      return false;
    }
    return true;
  };

  const markHostForBrowserProxy = (urlStr: string): void => {
    const host = getUrlHost(urlStr);
    if (host) {
      browserProxyHosts.set(host, Date.now() + BROWSER_PROXY_HOST_TTL_MS);
    }
  };

  const rewriteHlsPlaylist = (playlistText: string, finalUrl: string, referer: string): string => {
    let rawParentQuery = '';
    try {
      rawParentQuery = new URL(finalUrl).search.replace(/^\?/, '');
    } catch (_) {}

    const rewriteUri = (rawUri: string): string => {
      try {
        const resolved = new URL(rawUri, finalUrl);
        let targetStr = resolved.toString();
        if (rawParentQuery && !resolved.searchParams.has('t')) {
          const sep = targetStr.includes('?') ? '&' : '?';
          targetStr = `${targetStr}${sep}${rawParentQuery}`;
        }
        return `/api/proxy/hls?url=${encodeURIComponent(targetStr)}&ref=${encodeURIComponent(referer)}`;
      } catch (_) {
        return rawUri;
      }
    };

    return playlistText
      .split(/\r?\n/)
      .map((line) => {
        const trimmed = line.trim();
        if (!trimmed) return line;
        if (trimmed.startsWith('#')) {
          return line.replace(/URI="([^"]+)"/g, (_match, uri) => `URI="${rewriteUri(uri)}"`);
        }
        return rewriteUri(trimmed);
      })
      .join('\n');
  };

  const sendBufferProxyResponse = (
    reply: any,
    status: number,
    contentTypeHeader: string,
    finalUrl: string,
    referer: string,
    bodyBuffer: Buffer,
    extraHeaders?: { contentRange?: string; acceptRanges?: string }
  ) => {
    const contentType = (contentTypeHeader || '').toLowerCase();
    const pathname = new URL(finalUrl).pathname.toLowerCase();
    const isPlaylistByHeader =
      pathname.endsWith('.m3u8') ||
      pathname.endsWith('.m3u') ||
      contentType.includes('mpegurl') ||
      contentType.includes('vnd.apple.mpegurl');
    const head = bodyBuffer
      .subarray(0, 64)
      .toString('utf-8')
      .replace(/^\uFEFF/, '')
      .trimStart();

    if (isPlaylistByHeader || head.startsWith('#EXTM3U')) {
      const rewritten = rewriteHlsPlaylist(bodyBuffer.toString('utf-8'), finalUrl, referer);
      reply.header('Content-Type', 'application/vnd.apple.mpegurl; charset=utf-8');
      reply.header('Access-Control-Allow-Origin', '*');
      reply.header('Cache-Control', 'no-cache');
      return reply.status(status).send(rewritten);
    }

    reply.header('Content-Type', contentTypeHeader || 'application/octet-stream');
    reply.header('Access-Control-Allow-Origin', '*');
    reply.header('Cache-Control', 'public, max-age=300');
    reply.header('Content-Length', bodyBuffer.byteLength);
    if (extraHeaders?.contentRange) reply.header('Content-Range', extraHeaders.contentRange);
    if (extraHeaders?.acceptRanges) reply.header('Accept-Ranges', extraHeaders.acceptRanges);
    return reply.status(status).send(bodyBuffer);
  };

  // Web Player Frontend (UI) & PWA Static Assets
  const resolvePublicFile = (relPath: string): string | null => {
    const normalized = path.posix.normalize(relPath).replace(/^\/+/, '');
    if (!normalized || normalized.startsWith('..') || normalized.includes('..\\')) {
      return null;
    }
    const baseDirs = [
      path.resolve(process.cwd(), 'public'),
      path.resolve(process.cwd(), 'Backend API/public'),
      path.resolve(__dirname, '../../public'),
      path.resolve(__dirname, '../public'),
    ];
    for (const base of baseDirs) {
      const candidate = path.resolve(base, normalized);
      if (candidate.startsWith(base + path.sep) && fs.existsSync(candidate)) {
        return candidate;
      }
    }
    return null;
  };

  const servePlayer = async (_req: any, reply: any) => {
    const filePath = resolvePublicFile('index.html');
    if (filePath) {
      const html = fs.readFileSync(filePath, 'utf-8');
      return reply.type('text/html; charset=utf-8').send(html);
    }
    return reply.status(404).send({ error: 'Web player index.html not found' });
  };

  fastify.get('/player', servePlayer);

  fastify.get('/manifest.webmanifest', async (_req, reply) => {
    const filePath = resolvePublicFile('manifest.webmanifest');
    if (!filePath) {
      return reply.status(404).send({ error: 'manifest.webmanifest not found' });
    }
    reply.header('Cache-Control', 'no-cache');
    return reply.type('application/manifest+json; charset=utf-8').send(fs.readFileSync(filePath, 'utf-8'));
  });

  fastify.get('/sw.js', async (_req, reply) => {
    const filePath = resolvePublicFile('sw.js');
    if (!filePath) {
      return reply.status(404).send({ error: 'sw.js not found' });
    }
    reply.header('Cache-Control', 'no-cache, no-store, must-revalidate');
    reply.header('Service-Worker-Allowed', '/');
    return reply.type('application/javascript; charset=utf-8').send(fs.readFileSync(filePath, 'utf-8'));
  });

  const ALLOWED_PWA_ICONS = new Set([
    'icon-192.png',
    'icon-512.png',
    'icon-maskable-512.png',
    'apple-touch-icon.png',
  ]);

  fastify.get<{ Params: { filename: string } }>('/icons/:filename', async (req, reply) => {
    const { filename } = req.params;
    if (!ALLOWED_PWA_ICONS.has(filename)) {
      return reply.status(404).send({ error: 'Icon not found' });
    }
    const filePath = resolvePublicFile(`icons/${filename}`);
    if (!filePath) {
      return reply.status(404).send({ error: 'Icon file missing' });
    }
    reply.header('Cache-Control', 'public, max-age=86400');
    return reply.type('image/png').send(fs.readFileSync(filePath));
  });

  // Health and Status
  fastify.get('/health', async () => {
    return {
      status: 'ok',
      timestamp: new Date().toISOString(),
      session: engine.getSessionStatus(),
    };
  });

  // Movies list
  fastify.get<{
    Querystring: { page?: string; limit?: string; sort?: string; genre?: string };
  }>('/api/movies', async (req, reply) => {
    const { page = '1', limit = '20', sort, genre } = req.query;
    const cacheKey = `movies:${page}:${limit}:${sort || ''}:${genre || ''}`;

    const cached = globalCache.get(cacheKey);
    if (cached) {
      return cached;
    }

    const queryParams = new URLSearchParams({ page, limit });
    if (sort) queryParams.set('sort', sort);
    if (genre) queryParams.set('genre', genre);

    const path = `/api/movies?${queryParams.toString()}`;
    const result = await engine.executeFetch(path);

    if (result.status === 200 && result.data) {
      globalCache.set(cacheKey, result.data, 15 * 60 * 1000); // 15 min cache
      return result.data;
    }

    return reply.status(result.status).send(result.data);
  });

  // Series list
  fastify.get<{
    Querystring: { page?: string; limit?: string; sort?: string; genre?: string };
  }>('/api/series', async (req, reply) => {
    const { page = '1', limit = '20', sort, genre } = req.query;
    const cacheKey = `series:${page}:${limit}:${sort || ''}:${genre || ''}`;

    const cached = globalCache.get(cacheKey);
    if (cached) {
      return cached;
    }

    const queryParams = new URLSearchParams({ page, limit });
    if (sort) queryParams.set('sort', sort);
    if (genre) queryParams.set('genre', genre);

    const path = `/api/series?${queryParams.toString()}`;
    const result = await engine.executeFetch(path);

    if (result.status === 200 && result.data) {
      globalCache.set(cacheKey, result.data, 15 * 60 * 1000);
      return result.data;
    }

    return reply.status(result.status).send(result.data);
  });

  // Movie detail
  fastify.get<{ Params: { slug: string } }>('/api/movies/:slug', async (req, reply) => {
    const { slug } = req.params;
    const cacheKey = `movie_detail:${slug}`;

    const cached = globalCache.get(cacheKey);
    if (cached) {
      return cached;
    }

    const result = await engine.executeFetch(`/api/movies/${slug}`);
    if (result.status === 200 && result.data) {
      globalCache.set(cacheKey, result.data, 30 * 60 * 1000); // 30 min cache
      return result.data;
    }

    return reply.status(result.status).send(result.data);
  });

  // Series detail
  fastify.get<{ Params: { slug: string } }>('/api/series/:slug', async (req, reply) => {
    const { slug } = req.params;
    const cacheKey = `series_detail:${slug}`;

    const cached = globalCache.get(cacheKey);
    if (cached) {
      return cached;
    }

    const result = await engine.executeFetch(`/api/series/${slug}`);
    if (result.status === 200 && result.data) {
      globalCache.set(cacheKey, result.data, 30 * 60 * 1000);
      return result.data;
    }

    return reply.status(result.status).send(result.data);
  });

  // Episode detail
  fastify.get<{
    Params: { slug: string; season: string; episode: string };
  }>('/api/series/:slug/season/:season/episode/:episode', async (req, reply) => {
    const { slug, season, episode } = req.params;
    const cacheKey = `episode:${slug}:${season}:${episode}`;

    const cached = globalCache.get(cacheKey);
    if (cached) {
      return cached;
    }

    const result = await engine.executeFetch(`/api/series/${slug}/season/${season}/episode/${episode}`);
    if (result.status === 200 && result.data) {
      globalCache.set(cacheKey, result.data, 30 * 60 * 1000);
      return result.data;
    }

    return reply.status(result.status).send(result.data);
  });

  // Genres
  fastify.get('/api/genres', async (_req, reply) => {
    const cacheKey = 'genres:all';
    const cached = globalCache.get(cacheKey);
    if (cached) {
      return cached;
    }

    const result = await engine.executeFetch('/api/genres');
    if (result.status === 200 && result.data) {
      globalCache.set(cacheKey, result.data, 2 * 60 * 60 * 1000); // 2 hours
      return result.data;
    }

    return reply.status(result.status).send(result.data);
  });

  // Search
  fastify.get<{ Querystring: { q?: string } }>('/api/search', async (req, reply) => {
    const query = req.query.q?.trim();
    if (!query) {
      return { results: [], total: 0 };
    }

    const cacheKey = `search:${query.toLowerCase()}`;
    const cached = globalCache.get(cacheKey);
    if (cached) {
      return cached;
    }

    const result = await engine.executeFetch(`/api/search?q=${encodeURIComponent(query)}`);
    if (result.status === 200 && result.data) {
      globalCache.set(cacheKey, result.data, 10 * 60 * 1000);
      return result.data;
    }

    return reply.status(result.status).send(result.data);
  });

  // Play info (gateToken & countdown)
  const handlePlayInfo = async (req: any, reply: any) => {
    const { contentType, id } = req.params;
    await engine.ensureAuthenticated();
    let result = await engine.executeFetch(`/api/watch/play-info/${contentType}/${id}`);
    if (result.status === 401 || result.status === 403) {
      req.log.warn(`[API] Play-info returned ${result.status}, refreshing user session...`);
      await engine.ensureAuthenticated(true);
      result = await engine.executeFetch(`/api/watch/play-info/${contentType}/${id}`);
    }
    return reply.status(result.status).send(result.data);
  };
  fastify.get('/api/watch/play-info/:contentType/:id', handlePlayInfo);
  fastify.get('/watch/play-info/:contentType/:id', handlePlayInfo);

  // Claim session
  const handleClaim = async (req: any, reply: any) => {
    const { gateToken, verificationToken } = req.body || {};
    if (!gateToken) {
      return reply.status(400).send({ error: 'gateToken is required' });
    }

    await engine.ensureAuthenticated();

    const did = engine.extractDidFromGateToken(gateToken);
    if (did) {
      await engine.setDidCookie(did);
    }

    const claimBody: Record<string, any> = { gateToken };
    if (verificationToken && typeof verificationToken === 'string' && verificationToken.trim()) {
      claimBody.verificationToken = verificationToken.trim();
    }

    let result = await engine.executeFetch('/api/watch/session/claim', {
      method: 'POST',
      body: claimBody,
    });

    const errCode = result.data && typeof result.data === 'object' ? String(result.data.code || '') : '';
    const isVerificationOrLimit =
      errCode === 'VERIFICATION_REQUIRED' ||
      errCode === 'TURNSTILE_REQUIRED' ||
      errCode === 'RATE_LIMITED' ||
      errCode.includes('LIMIT');

    if ((result.status === 403 || result.status === 401) && !isVerificationOrLimit && !verificationToken) {
      req.log.warn(`[API] Claim returned ${result.status}, re-authenticating...`);
      await engine.ensureAuthenticated(true);
      if (did) {
        await engine.setDidCookie(did);
      }
      result = await engine.executeFetch('/api/watch/session/claim', {
        method: 'POST',
        body: claimBody,
      });
    }

    return reply.status(result.status).send(result.data);
  };
  fastify.post('/api/watch/session/claim', handleClaim);
  fastify.post('/watch/session/claim', handleClaim);

  // Redeem Play (Majorplay CDN / IDLIX Session Redeem)
  const handleRedeem = async (req: any, reply: any) => {
    let { url, claim, mode = 'browser' } = req.body || {};
    if (!claim) {
      return reply.status(400).send({ error: 'claim is required' });
    }

    let targetEndpoint = url || '/api/watch/session/redeem';
    if (
      req.url?.includes('/watch/session/redeem') ||
      req.url?.includes('/api/watch/session/redeem') ||
      targetEndpoint.includes('/watch/session/redeem')
    ) {
      targetEndpoint = '/api/watch/session/redeem';
    } else if (targetEndpoint.startsWith('/watch')) {
      targetEndpoint = '/api' + targetEndpoint;
    }

    let result = await engine.redeemPlaybackUrl(targetEndpoint, claim, mode);

    if (result.status === 401 || result.status === 403) {
      req.log.warn(`[API] Redeem returned ${result.status}, re-authenticating...`);
      await engine.ensureAuthenticated(true);
      result = await engine.redeemPlaybackUrl(targetEndpoint, claim, mode);
    }

    return reply.status(result.status).send(result.data);
  };

  fastify.post('/api/watch/redeem', handleRedeem);
  fastify.post('/api/watch/session/redeem', handleRedeem);
  fastify.post('/watch/session/redeem', handleRedeem);

  // High-performance All-in-One Playback Resolver
  fastify.get<{
    Querystring: { contentType?: string; contentId?: string; contentTitle?: string; slug?: string };
  }>('/api/playback/resolve', async (req, reply) => {
    const { contentType, contentId, contentTitle, slug } = req.query;
    if (!contentType || !contentId) {
      return reply.status(400).send({ error: 'contentType and contentId are required' });
    }

    try {
      const playback = await engine.resolvePlayback(contentType, contentId, contentTitle, slug);
      return playback;
    } catch (err: any) {
      req.log.error(err, 'Failed to resolve stream playback');
      return reply.status(500).send({
        error: err?.message || 'Failed to resolve stream playback',
      });
    }
  });

  // Web Player HLS Proxy (bypasses browser CORS/Referer blocks and preserves ?t= token across manifests & segments)
  fastify.get<{
    Querystring: { url?: string; ref?: string };
  }>('/api/proxy/hls', async (req, reply) => {
    const targetUrl = req.query.url?.trim();
    if (!targetUrl || (!targetUrl.startsWith('http://') && !targetUrl.startsWith('https://'))) {
      return reply.status(400).send({ error: 'Valid http(s) url parameter is required' });
    }

    const activeOrigin = engine.getSessionStatus().targetUrl || 'https://z4.idlixku.com';
    const rawRef = req.query.ref?.trim();
    const referer =
      rawRef && (rawRef.startsWith('http://') || rawRef.startsWith('https://'))
        ? rawRef
        : `${activeOrigin}/`;

    const buildHeaders = (refUrl: string, includeOrigin: boolean): Record<string, string> => {
      const headers: Record<string, string> = {
        'User-Agent':
          'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36',
        Accept: '*/*',
        Referer: refUrl,
      };
      if (includeOrigin) {
        try {
          headers.Origin = new URL(refUrl).origin;
        } catch (_) {}
      }
      if (typeof req.headers.range === 'string' && req.headers.range) {
        headers.Range = req.headers.range;
      }
      return headers;
    };

    const rangeHeader = typeof req.headers.range === 'string' && req.headers.range ? req.headers.range : undefined;

    const tryBrowserFallback = async () => {
      const browserRes = await engine.fetchViaBrowser(targetUrl, { range: rangeHeader });
      if (browserRes.status < 200 || browserRes.status >= 300) {
        return reply.status(browserRes.status).send({ error: `Upstream HLS returned ${browserRes.status}` });
      }
      return sendBufferProxyResponse(
        reply,
        browserRes.status,
        browserRes.contentType,
        browserRes.finalUrl,
        referer,
        browserRes.bodyBuffer,
        {
          contentRange: browserRes.contentRange,
          acceptRanges: browserRes.acceptRanges,
        }
      );
    };

    try {
      if (shouldPreferBrowserProxy(targetUrl)) {
        return await tryBrowserFallback();
      }

      let upstreamRes = await fetch(targetUrl, {
        headers: buildHeaders(referer, true),
        redirect: 'follow',
        signal: AbortSignal.timeout(25000),
      });

      // Some CDNs reject cross-origin Origin or prefer same-origin / legacy idlix Referer
      if (upstreamRes.status === 403) {
        const selfReferer = `${new URL(targetUrl).origin}/`;
        upstreamRes = await fetch(targetUrl, {
          headers: buildHeaders(selfReferer, false),
          redirect: 'follow',
          signal: AbortSignal.timeout(25000),
        });
      }

      if (upstreamRes.status === 403 && referer !== 'https://z4.idlixku.com/') {
        upstreamRes = await fetch(targetUrl, {
          headers: buildHeaders('https://z4.idlixku.com/', true),
          redirect: 'follow',
          signal: AbortSignal.timeout(25000),
        });
      }

      if (!upstreamRes.ok) {
        return reply.status(upstreamRes.status).send({ error: `Upstream HLS returned ${upstreamRes.status}` });
      }

      const finalUrl = upstreamRes.url || targetUrl;
      const contentType = (upstreamRes.headers.get('content-type') || '').toLowerCase();
      const pathname = new URL(finalUrl).pathname.toLowerCase();
      const isPlaylistByHeader =
        pathname.endsWith('.m3u8') ||
        pathname.endsWith('.m3u') ||
        contentType.includes('mpegurl') ||
        contentType.includes('vnd.apple.mpegurl');
      const isDefinitelyBinaryMedia =
        contentType.startsWith('video/') ||
        contentType.startsWith('audio/') ||
        /\.(ts|m4s|mp4|aac|mp3)$/.test(pathname);

      let looksLikeM3u8 = isPlaylistByHeader;
      let bodyReader: ReadableStreamDefaultReader<Uint8Array> | null = null;
      const initialChunks: Uint8Array[] = [];
      let initialLen = 0;

      if (!looksLikeM3u8 && !isDefinitelyBinaryMedia && upstreamRes.body) {
        bodyReader = upstreamRes.body.getReader();
        while (initialLen < 32) {
          const { done, value } = await bodyReader.read();
          if (done) break;
          if (value && value.byteLength > 0) {
            initialChunks.push(value);
            initialLen += value.byteLength;
          }
        }
        const head = Buffer.concat(initialChunks)
          .subarray(0, 64)
          .toString('utf-8')
          .replace(/^\uFEFF/, '')
          .trimStart();
        if (head.startsWith('#EXTM3U')) {
          looksLikeM3u8 = true;
        }
      }

      if (looksLikeM3u8) {
        let playlistText = '';
        if (bodyReader) {
          try {
            while (true) {
              const { done, value } = await bodyReader.read();
              if (done) break;
              if (value && value.byteLength > 0) {
                initialChunks.push(value);
              }
            }
          } finally {
            bodyReader.releaseLock();
            bodyReader = null;
          }
          playlistText = Buffer.concat(initialChunks).toString('utf-8');
        } else {
          playlistText = await upstreamRes.text();
        }

        const rewritten = rewriteHlsPlaylist(playlistText, finalUrl, referer);

        reply.header('Content-Type', 'application/vnd.apple.mpegurl; charset=utf-8');
        reply.header('Access-Control-Allow-Origin', '*');
        reply.header('Cache-Control', 'no-cache');
        return reply.send(rewritten);
      }

      reply.header('Content-Type', upstreamRes.headers.get('content-type') || 'application/octet-stream');
      reply.header('Access-Control-Allow-Origin', '*');
      reply.header('Cache-Control', 'public, max-age=300');

      const passthroughHeaders = ['content-length', 'content-range', 'accept-ranges'];
      for (const h of passthroughHeaders) {
        const val = upstreamRes.headers.get(h);
        if (val) reply.header(h, val);
      }

      if (bodyReader) {
        const reader = bodyReader;
        const prefetched = initialChunks;
        async function* streamWithPrefix() {
          try {
            for (const chunk of prefetched) {
              yield chunk;
            }
            while (true) {
              const { done, value } = await reader.read();
              if (done) break;
              if (value && value.byteLength > 0) {
                yield value;
              }
            }
          } finally {
            reader.releaseLock();
          }
        }
        return reply.status(upstreamRes.status).send(Readable.from(streamWithPrefix()));
      }
      if (upstreamRes.body) {
        return reply.status(upstreamRes.status).send(Readable.fromWeb(upstreamRes.body as any));
      }
      const fallbackBuf = Buffer.from(await upstreamRes.arrayBuffer());
      return reply.status(upstreamRes.status).send(fallbackBuf);
    } catch (err: any) {
      req.log.warn({ err: err?.message, host: getUrlHost(targetUrl) }, 'Node HLS fetch failed, trying Chromium fallback');
      markHostForBrowserProxy(targetUrl);
      try {
        return await tryBrowserFallback();
      } catch (fallbackErr: any) {
        req.log.error(fallbackErr, 'HLS proxy failed (including Chromium fallback)');
        return reply.status(502).send({ error: fallbackErr?.message || err?.message || 'Failed to proxy HLS stream' });
      }
    }
  });

  // Web Player Subtitle Proxy (adds CORS headers and converts .srt to WebVTT on the fly)
  fastify.get<{
    Querystring: { url?: string };
  }>('/api/proxy/subtitle', async (req, reply) => {
    let targetUrl = req.query.url?.trim() || '';
    if (!targetUrl) {
      return reply.status(400).send({ error: 'url parameter is required' });
    }

    const activeOrigin = engine.getSessionStatus().targetUrl || 'https://z4.idlixku.com';
    if (targetUrl.startsWith('/')) {
      targetUrl = `${activeOrigin}${targetUrl}`;
    }

    if (!targetUrl.startsWith('http://') && !targetUrl.startsWith('https://')) {
      return reply.status(400).send({ error: 'Valid http(s) url parameter is required' });
    }

    const sendSubtitleText = (rawText: string) => {
      let text = rawText.replace(/^\uFEFF/, '').replace(/\r\n/g, '\n');
      if (!text.trimStart().startsWith('WEBVTT')) {
        // Convert SRT timestamps (HH:MM:SS,mmm -> HH:MM:SS.mmm) for HTML5 <track>
        text = 'WEBVTT\n\n' + text.replace(/(\d{2}:\d{2}:\d{2}),(\d{3})/g, '$1.$2');
      }
      reply.header('Content-Type', 'text/vtt; charset=utf-8');
      reply.header('Access-Control-Allow-Origin', '*');
      reply.header('Cache-Control', 'public, max-age=3600');
      return reply.send(text);
    };

    const trySubtitleBrowserFallback = async () => {
      const browserRes = await engine.fetchViaBrowser(targetUrl);
      if (browserRes.status < 200 || browserRes.status >= 300) {
        return reply.status(browserRes.status).send({ error: `Upstream subtitle returned ${browserRes.status}` });
      }
      return sendSubtitleText(browserRes.bodyBuffer.toString('utf-8'));
    };

    try {
      if (shouldPreferBrowserProxy(targetUrl)) {
        return await trySubtitleBrowserFallback();
      }

      const subHeaders: Record<string, string> = {
        'User-Agent':
          'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36',
        Accept: 'text/vtt, text/plain, */*',
        Referer: `${activeOrigin}/`,
        Origin: activeOrigin,
      };
      let subRes = await fetch(targetUrl, {
        headers: subHeaders,
        redirect: 'follow',
        signal: AbortSignal.timeout(15000),
      });

      if (subRes.status === 403) {
        const selfOrigin = new URL(targetUrl).origin;
        subRes = await fetch(targetUrl, {
          headers: {
            'User-Agent': subHeaders['User-Agent'],
            Accept: subHeaders.Accept,
            Referer: `${selfOrigin}/`,
          },
          redirect: 'follow',
          signal: AbortSignal.timeout(15000),
        });
      }

      if (!subRes.ok) {
        return reply.status(subRes.status).send({ error: `Upstream subtitle returned ${subRes.status}` });
      }

      return sendSubtitleText(await subRes.text());
    } catch (err: any) {
      req.log.warn({ err: err?.message, host: getUrlHost(targetUrl) }, 'Node subtitle fetch failed, trying Chromium fallback');
      markHostForBrowserProxy(targetUrl);
      try {
        return await trySubtitleBrowserFallback();
      } catch (fallbackErr: any) {
        req.log.error(fallbackErr, 'Subtitle proxy failed (including Chromium fallback)');
        return reply.status(502).send({ error: fallbackErr?.message || err?.message || 'Failed to proxy subtitle' });
      }
    }
  });

  // ==========================================
  // Auto-Update Engine (Connected to Novantama/IDLIX-Player)
  // ==========================================
  const resolveProjectRoot = () => {
    const candidates = [
      path.resolve(process.cwd()),
      path.resolve(process.cwd(), '..'),
      path.resolve(__dirname, '../../../'),
      path.resolve(__dirname, '../../'),
    ];
    for (const dir of candidates) {
      if (fs.existsSync(path.join(dir, 'releases.ini'))) {
        return dir;
      }
    }
    return path.resolve(process.cwd(), '..');
  };

  const resolveGitRoot = (): string | null => {
    const projectRoot = resolveProjectRoot();
    const candidates = [
      projectRoot,
      path.resolve(projectRoot, '..'),
      path.resolve(process.cwd()),
      path.resolve(process.cwd(), '..'),
    ];
    for (const dir of candidates) {
      if (fs.existsSync(path.join(dir, '.git'))) {
        return dir;
      }
    }
    return null;
  };

  const runGit = async (args: string[], cwd: string, timeoutMs = 20000) => {
    const result = await execFileAsync('git', args, {
      cwd,
      timeout: timeoutMs,
      windowsHide: true,
    });
    return {
      stdout: (result.stdout || '').trim(),
      stderr: (result.stderr || '').trim(),
    };
  };

  const runNpm = async (args: string[], cwd: string, timeoutMs = 120000) => {
    const result =
      process.platform === 'win32'
        ? await execFileAsync('cmd.exe', ['/d', '/s', '/c', 'npm.cmd', ...args], {
            cwd,
            timeout: timeoutMs,
            windowsHide: true,
          })
        : await execFileAsync('npm', args, {
            cwd,
            timeout: timeoutMs,
          });
    return {
      stdout: (result.stdout || '').trim(),
      stderr: (result.stderr || '').trim(),
    };
  };

  let isGitUpdating = false;

  // ==========================================
  // One-Click GitHub Repository Update Endpoints
  // ==========================================
  fastify.get('/api/system/git-status', async () => {
    const gitRoot = resolveGitRoot();
    if (!gitRoot) {
      return { supported: false, message: 'Folder ini bukan repository Git.' };
    }

    try {
      const branch = (await runGit(['rev-parse', '--abbrev-ref', 'HEAD'], gitRoot)).stdout || 'main';
      let fetchError: string | null = null;
      try {
        await runGit(['fetch', 'origin', branch, '--quiet'], gitRoot, 20000);
      } catch (err: any) {
        fetchError = err?.stderr?.trim() || err?.message || 'Gagal menghubungi origin GitHub';
      }

      const localCommit = (await runGit(['rev-parse', '--short', 'HEAD'], gitRoot)).stdout;
      const localMessage = (await runGit(['log', '-1', '--pretty=%s', 'HEAD'], gitRoot)).stdout;
      const statusOut = (await runGit(['status', '--porcelain'], gitRoot)).stdout;

      let behindCount = 0;
      let remoteCommit = localCommit;
      let remoteMessage = localMessage;

      if (!fetchError) {
        const behindRaw = (await runGit(['rev-list', '--count', `HEAD..origin/${branch}`], gitRoot)).stdout;
        behindCount = parseInt(behindRaw, 10) || 0;
        remoteCommit = (await runGit(['rev-parse', '--short', `origin/${branch}`], gitRoot)).stdout;
        remoteMessage = (await runGit(['log', '-1', '--pretty=%s', `origin/${branch}`], gitRoot)).stdout;
      }

      return {
        supported: true,
        branch,
        localCommit,
        localMessage,
        remoteCommit,
        remoteMessage,
        behindCount,
        hasUpdate: behindCount > 0,
        hasLocalChanges: statusOut.length > 0,
        isUpdating: isGitUpdating,
        fetchError,
      };
    } catch (err: any) {
      return {
        supported: false,
        message: err?.message || 'Git tidak tersedia di komputer ini.',
      };
    }
  });

  fastify.post('/api/system/git-update', async (_req, reply) => {
    if (isGitUpdating) {
      return reply.status(409).send({
        success: false,
        message: 'Proses update sedang berjalan, mohon tunggu...',
      });
    }

    const gitRoot = resolveGitRoot();
    if (!gitRoot) {
      return reply.status(400).send({
        success: false,
        message: 'Repository Git tidak ditemukan.',
      });
    }

    isGitUpdating = true;
    try {
      const branch = (await runGit(['rev-parse', '--abbrev-ref', 'HEAD'], gitRoot)).stdout || 'main';
      const beforeCommit = (await runGit(['rev-parse', '--short', 'HEAD'], gitRoot)).stdout;

      await runGit(['fetch', 'origin', branch], gitRoot, 30000);
      const behindRaw = (await runGit(['rev-list', '--count', `HEAD..origin/${branch}`], gitRoot)).stdout;
      const behindCount = parseInt(behindRaw, 10) || 0;

      if (behindCount === 0) {
        return {
          success: true,
          updated: false,
          branch,
          beforeCommit,
          afterCommit: beforeCommit,
          rebuilt: false,
          restartRequired: false,
          message: 'Repository sudah versi terbaru.',
        };
      }

      try {
        await runGit(['pull', '--ff-only', 'origin', branch], gitRoot, 60000);
      } catch (err: any) {
        return reply.status(409).send({
          success: false,
          message: 'Gagal menarik update (ada konflik dengan perubahan lokal atau gagal terhubung ke GitHub).',
          detail: err?.stderr?.trim() || err?.message,
        });
      }

      const afterCommit = (await runGit(['rev-parse', '--short', 'HEAD'], gitRoot)).stdout;
      const latestMessage = (await runGit(['log', '-1', '--pretty=%s', 'HEAD'], gitRoot)).stdout;
      const changedFilesRaw = (await runGit(['diff', '--name-only', beforeCommit, afterCommit], gitRoot)).stdout;
      const changedFiles = changedFilesRaw
        .split(/\r?\n/)
        .map((line) => line.trim())
        .filter(Boolean);

      const backendDir = fs.existsSync(path.join(gitRoot, 'Backend API/package.json'))
        ? path.join(gitRoot, 'Backend API')
        : gitRoot;

      const depsChanged = changedFiles.some(
        (file) => /Backend API\/package(-lock)?\.json$/i.test(file) || /^package(-lock)?\.json$/i.test(file)
      );
      if (depsChanged) {
        await runNpm(['install'], backendDir, 180000);
      }

      const backendCodeChanged = changedFiles.some((file) =>
        /(?:^Backend API\/|^)(src\/|package\.json$|tsconfig\.json$)/i.test(file)
      );
      let rebuilt = false;
      let restartRequired = false;
      if (backendCodeChanged) {
        await runNpm(['run', 'build'], backendDir, 120000);
        rebuilt = true;
        restartRequired = true;
      }

      return {
        success: true,
        updated: beforeCommit !== afterCommit,
        branch,
        beforeCommit,
        afterCommit,
        latestMessage,
        rebuilt,
        restartRequired,
        message: restartRequired
          ? `Berhasil update (${beforeCommit} -> ${afterCommit}) & rebuild backend. Restart server agar perubahan backend aktif.`
          : `Berhasil update (${beforeCommit} -> ${afterCommit}). Langsung aktif, silakan refresh browser.`,
      };
    } catch (err: any) {
      return reply.status(500).send({
        success: false,
        message: err?.message || 'Terjadi kesalahan saat memperbarui repository.',
      });
    } finally {
      isGitUpdating = false;
    }
  });

  const parseReleasesIni = (rootDir: string) => {
    const iniPath = path.join(rootDir, 'releases.ini');
    const result: {
      iniFound: boolean;
      tv: { version?: string; link?: string };
      mobile: { version?: string; link?: string };
      ios: { version?: string; link?: string };
    } = { iniFound: false, tv: {}, mobile: {}, ios: {} };

    if (!fs.existsSync(iniPath)) return result;
    result.iniFound = true;
    const lines = fs.readFileSync(iniPath, 'utf-8').split(/\r?\n/);
    let section: 'tv' | 'mobile' | 'ios' | null = null;
    for (const rawLine of lines) {
      const line = rawLine.trim();
      if (/^\[TV\]$/i.test(line)) {
        section = 'tv';
      } else if (/^\[Mobile\]$/i.test(line)) {
        section = 'mobile';
      } else if (/^\[iOS\]$/i.test(line)) {
        section = 'ios';
      } else if (line.startsWith('[')) {
        section = null;
      } else if (section) {
        if (line.startsWith('Version=')) {
          result[section].version = line.slice('Version='.length).trim();
        } else if (line.startsWith('Link=')) {
          result[section].link = line.slice('Link='.length).trim();
        }
      }
    }
    return result;
  };

  const resolveLocalApk = (rootDir: string, platform: 'tv' | 'mobile', version?: string) => {
    const subDir = platform === 'tv' ? 'APK_Installers/Android_TV' : 'APK_Installers/Mobile_HP';
    const prefix = platform === 'tv' ? 'Idlix-TV' : 'Idlix-Mobile';
    const dirPath = path.join(rootDir, subDir);
    if (!fs.existsSync(dirPath)) return null;

    if (version) {
      const cleanVersion = version.replace(/^v/i, '');
      const preferredName = `${prefix}-v${cleanVersion}.apk`;
      const preferredPath = path.join(dirPath, preferredName);
      if (fs.existsSync(preferredPath)) {
        return { filePath: preferredPath, fileName: preferredName };
      }
    }

    const apkFiles = fs
      .readdirSync(dirPath)
      .filter((name) => name.toLowerCase().endsWith('.apk'))
      .map((name) => {
        const fullPath = path.join(dirPath, name);
        return { filePath: fullPath, fileName: name, mtimeMs: fs.statSync(fullPath).mtimeMs };
      })
      .sort((a, b) => b.mtimeMs - a.mtimeMs);

    if (apkFiles.length > 0) {
      return { filePath: apkFiles[0].filePath, fileName: apkFiles[0].fileName };
    }
    return null;
  };

  const resolveLocalIpa = (rootDir: string, version?: string) => {
    const candidateDirs = [
      path.join(rootDir, 'APK_Installers/iOS'),
      path.join(rootDir, 'app-ios/build'),
    ];
    const cleanVersion = version ? version.replace(/^v/i, '') : undefined;

    for (const dirPath of candidateDirs) {
      if (!fs.existsSync(dirPath)) continue;
      if (cleanVersion) {
        const preferredName = `Idlix-iOS-v${cleanVersion}-unsigned.ipa`;
        const preferredPath = path.join(dirPath, preferredName);
        if (fs.existsSync(preferredPath)) {
          return { filePath: preferredPath, fileName: preferredName };
        }
      }
      const ipaFiles = fs
        .readdirSync(dirPath)
        .filter((name) => name.toLowerCase().endsWith('.ipa'))
        .map((name) => {
          const fullPath = path.join(dirPath, name);
          return { filePath: fullPath, fileName: name, mtimeMs: fs.statSync(fullPath).mtimeMs };
        })
        .sort((a, b) => b.mtimeMs - a.mtimeMs);
      if (ipaFiles.length > 0) {
        return { filePath: ipaFiles[0].filePath, fileName: ipaFiles[0].fileName };
      }
    }
    return null;
  };

  // Serve releases.ini to Android TV & Mobile
  fastify.get('/api/update/releases.ini', async (_req, reply) => {
    const rootDir = resolveProjectRoot();
    const iniPath = path.join(rootDir, 'releases.ini');
    if (fs.existsSync(iniPath)) {
      const content = fs.readFileSync(iniPath, 'utf-8');
      return reply.type('text/plain; charset=utf-8').send(content);
    }
    return reply.status(404).send({ error: 'releases.ini not found' });
  });

  // Stream latest APK directly from local server at full Wi-Fi speeds
  fastify.get<{ Params: { platform: string } }>('/api/update/apk/:platform', async (req, reply) => {
    const { platform } = req.params;
    const rootDir = resolveProjectRoot();
    const plat = (platform || '').toLowerCase();

    let resolvedKey: 'tv' | 'mobile';
    if (plat === 'tv' || plat === 'android_tv') {
      resolvedKey = 'tv';
    } else if (plat === 'mobile' || plat === 'mobile_hp') {
      resolvedKey = 'mobile';
    } else {
      return reply.status(400).send({ error: 'Invalid platform. Use "tv" or "mobile".' });
    }

    const ini = parseReleasesIni(rootDir);
    const localApk = resolveLocalApk(rootDir, resolvedKey, ini[resolvedKey].version);
    if (!localApk || !fs.existsSync(localApk.filePath)) {
      return reply.status(404).send({ error: `APK file not found for platform: ${platform}` });
    }

    const stat = fs.statSync(localApk.filePath);
    reply.header('Content-Type', 'application/vnd.android.package-archive');
    reply.header('Content-Disposition', `attachment; filename="${localApk.fileName}"`);
    reply.header('Content-Length', stat.size);
    return reply.send(fs.createReadStream(localApk.filePath));
  });

  // Stream local iOS IPA if available, otherwise redirect to latest GitHub Release IPA
  const handleIosIpaDownload = async (_req: any, reply: any) => {
    const rootDir = resolveProjectRoot();
    const ini = parseReleasesIni(rootDir);
    const localIpa = resolveLocalIpa(rootDir, ini.ios.version);
    if (localIpa && fs.existsSync(localIpa.filePath)) {
      const stat = fs.statSync(localIpa.filePath);
      reply.header('Content-Type', 'application/octet-stream');
      reply.header('Content-Disposition', `attachment; filename="${localIpa.fileName}"`);
      reply.header('Content-Length', stat.size);
      return reply.send(fs.createReadStream(localIpa.filePath));
    }
    const cloudUrl =
      ini.ios.link ||
      'https://github.com/Novantama/IDLIX-Player/releases/download/v2.0.4/Idlix-iOS-v2.0.4-unsigned.ipa';
    return reply.redirect(cloudUrl);
  };
  fastify.get('/api/update/ipa/ios', handleIosIpaDownload);
  fastify.get('/api/update/ios', handleIosIpaDownload);

  // Status check for auto-update configuration
  fastify.get('/api/update/status', async (req, reply) => {
    const rootDir = resolveProjectRoot();
    const ini = parseReleasesIni(rootDir);
    const tvApk = resolveLocalApk(rootDir, 'tv', ini.tv.version);
    const mobileApk = resolveLocalApk(rootDir, 'mobile', ini.mobile.version);
    const iosIpa = resolveLocalIpa(rootDir, ini.ios.version);

    const host = req.headers.host || 'localhost:5376';
    const protocol = req.headers['x-forwarded-proto'] || 'http';

    return {
      status: 'ok',
      repository: 'https://github.com/Novantama/IDLIX-Player',
      iniFound: ini.iniFound,
      tv: {
        apkFound: Boolean(tvApk),
        localDownloadUrl: `${protocol}://${host}/api/update/apk/tv`,
        cloudDownloadUrl: ini.tv.link || 'https://github.com/Novantama/IDLIX-Player/releases/download/v2.0.4/Idlix-TV-v2.0.4.apk'
      },
      mobile: {
        apkFound: Boolean(mobileApk),
        localDownloadUrl: `${protocol}://${host}/api/update/apk/mobile`,
        cloudDownloadUrl: ini.mobile.link || 'https://github.com/Novantama/IDLIX-Player/releases/download/v2.0.4/Idlix-Mobile-v2.0.4.apk'
      },
      ios: {
        ipaFound: Boolean(iosIpa),
        localDownloadUrl: `${protocol}://${host}/api/update/ipa/ios`,
        cloudDownloadUrl: ini.ios.link || 'https://github.com/Novantama/IDLIX-Player/releases/download/v2.0.4/Idlix-iOS-v2.0.4-unsigned.ipa'
      }
    };
  });

  // ==========================================
  // IDLIX User Account Authentication Endpoints
  // ==========================================
  const handleAuthLogin = async (req: any, reply: any) => {
    const { identifier, email, username, password, replaceExistingSessions } = req.body || {};
    const targetIdent = identifier || email || username;
    if (!targetIdent || !password) {
      return reply.status(400).send({
        success: false,
        error: 'Email / Username dan Password wajib diisi',
        message: 'Email / Username dan Password wajib diisi',
        status: 'Gagal terhubung'
      });
    }

    const clientFp = typeof req.headers['x-client-fp'] === 'string' ? req.headers['x-client-fp'] : undefined;
    const authResult = await engine.loginWithCredentials(
      targetIdent,
      password,
      replaceExistingSessions === true,
      clientFp
    );
    const { httpStatus, ...payload } = authResult;
    if (authResult.success) {
      return reply.status(200).send(payload);
    } else {
      return reply.status(httpStatus || 401).send(payload);
    }
  };

  const handleAuthStatus = async (_req: any, reply: any) => {
    return reply.send(engine.getAuthStatus());
  };

  const handleAuthMe = async (_req: any, reply: any) => {
    const res = await engine.getAuthMe();
    return reply.status(res.status).send(res.data);
  };

  const handleAuthRefresh = async (req: any, reply: any) => {
    const bootstrap = req.query?.bootstrap != null ? String(req.query.bootstrap) : '0';
    const res = await engine.refreshAuthSession(bootstrap);
    return reply.status(res.status).send(res.data);
  };

  const handleAuthLogout = async (req: any, reply: any) => {
    const scope = req.body?.scope === 'everywhere' ? 'everywhere' : 'local';
    const res = await engine.logoutWithScope(scope);
    return reply.status(200).send(res);
  };

  const handleAuthSessions = async (_req: any, reply: any) => {
    const res = await engine.getAuthSessions();
    return reply.status(res.status).send(res.data);
  };

  const handleAuthRevokeSession = async (req: any, reply: any) => {
    const { sessionHandle } = req.body || {};
    if (!sessionHandle) {
      return reply.status(400).send({ error: 'sessionHandle is required' });
    }
    const res = await engine.revokeAuthSession(String(sessionHandle));
    return reply.status(res.status).send(res.data);
  };

  const handleAuthLogoutOthers = async (_req: any, reply: any) => {
    const res = await engine.logoutOtherAuthSessions();
    return reply.status(res.status).send(res.data);
  };

  fastify.post('/api/auth/login', handleAuthLogin);
  fastify.post('/auth/login', handleAuthLogin);
  fastify.get('/api/auth/status', handleAuthStatus);
  fastify.get('/auth/status', handleAuthStatus);
  fastify.get('/api/auth/me', handleAuthMe);
  fastify.get('/auth/me', handleAuthMe);
  fastify.post('/api/auth/refresh', handleAuthRefresh);
  fastify.post('/auth/refresh', handleAuthRefresh);
  fastify.post('/api/auth/logout', handleAuthLogout);
  fastify.post('/auth/logout', handleAuthLogout);
  fastify.get('/api/auth/sessions', handleAuthSessions);
  fastify.get('/auth/sessions', handleAuthSessions);
  fastify.post('/api/auth/sessions/revoke', handleAuthRevokeSession);
  fastify.post('/auth/sessions/revoke', handleAuthRevokeSession);
  fastify.post('/api/auth/sessions/logout-others', handleAuthLogoutOthers);
  fastify.post('/auth/sessions/logout-others', handleAuthLogoutOthers);

  // ==========================================
  // Account Watch Progress (Continue Watching) Proxy
  // ==========================================
  fastify.get('/api/watch-progress', async (_req, reply) => {
    const res = await engine.getWatchProgress();
    return reply.status(res.status).send(res.data);
  });

  fastify.get<{ Params: { contentType: string; contentId: string } }>(
    '/api/watch-progress/:contentType/:contentId',
    async (req, reply) => {
      const { contentType, contentId } = req.params;
      const res = await engine.getItemWatchProgress(contentType, contentId);
      return reply.status(res.status).send(res.data);
    }
  );

  fastify.patch('/api/watch-progress', async (req, reply) => {
    const res = await engine.updateWatchProgress(req.body || {});
    return reply.status(res.status).send(res.data);
  });

  fastify.delete<{ Params: { contentType: string; contentId: string } }>(
    '/api/watch-progress/:contentType/:contentId',
    async (req, reply) => {
      const { contentType, contentId } = req.params;
      const res = await engine.dismissWatchProgress(contentType, contentId);
      return reply.status(res.status).send(res.data);
    }
  );

  fastify.delete('/api/auth/me/watch-history', async (_req, reply) => {
    const res = await engine.clearWatchHistory();
    return reply.status(res.status).send(res.data);
  });

  fastify.post('/api/watch/session/refresh-claim', async (req, reply) => {
    const res = await engine.refreshPlaybackClaim(req.body || {});
    return reply.status(res.status).send(res.data);
  });

  fastify.get('/api/watch-progress/recommendations', async (_req, reply) => {
    const res = await engine.getWatchRecommendations();
    return reply.status(res.status).send(res.data);
  });

  fastify.get<{ Params: { username: string }; Querystring: { page?: string; limit?: string } }>(
    '/api/users/:username/watchlist',
    async (req, reply) => {
      const page = Number(req.query.page || 1) || 1;
      const limit = Number(req.query.limit || 40) || 40;
      const res = await engine.getUserWatchlist(req.params.username, page, limit);
      return reply.status(res.status).send(res.data);
    }
  );

  fastify.post('/api/watchlist', async (req, reply) => {
    const res = await engine.addToWatchlist(req.body || {});
    return reply.status(res.status).send(res.data);
  });

  fastify.delete('/api/watchlist', async (req, reply) => {
    const res = await engine.removeFromWatchlist(req.body || {});
    return reply.status(res.status).send(res.data);
  });

  // #4 Curated Homepage & Top 10 Trending Ranks
  fastify.get<{ Querystring: { view?: string } }>('/api/homepage', async (req, reply) => {
    const view = req.query.view || 'web-v1';
    const res = await engine.getHomepage(view);
    return reply.status(res.status).send(res.data);
  });

  fastify.get('/api/trending/ranks', async (_req, reply) => {
    const res = await engine.getTrendingRanks();
    return reply.status(res.status).send(res.data);
  });

  // #5 Multi-Viewing Profiles
  fastify.get('/api/viewing-profiles', async (_req, reply) => {
    const res = await engine.getViewingProfiles();
    return reply.status(res.status).send(res.data);
  });

  fastify.post('/api/viewing-profiles/select', async (req, reply) => {
    const res = await engine.selectViewingProfile(req.body || {});
    return reply.status(res.status).send(res.data);
  });

  // #6 Signals & Notifications
  fastify.get('/api/me/signals', async (_req, reply) => {
    const res = await engine.getUserSignals();
    return reply.status(res.status).send(res.data);
  });

  fastify.get<{ Querystring: { limit?: string; filter?: string } }>('/api/notifications', async (req, reply) => {
    const limit = Number(req.query.limit || 25) || 25;
    const filter = req.query.filter || 'all';
    const res = await engine.getNotifications(limit, filter);
    return reply.status(res.status).send(res.data);
  });

  fastify.post<{ Params: { id: string } }>('/api/notifications/:id/read', async (req, reply) => {
    const res = await engine.markNotificationRead(req.params.id);
    return reply.status(res.status).send(res.data);
  });

  fastify.post('/api/notifications/read-all', async (_req, reply) => {
    const res = await engine.markAllNotificationsRead();
    return reply.status(res.status).send(res.data);
  });

  fastify.delete<{ Params: { id: string } }>('/api/notifications/:id', async (req, reply) => {
    const res = await engine.dismissNotification(req.params.id);
    return reply.status(res.status).send(res.data);
  });

  // ==========================================
  // DNS-over-HTTPS (DoH) Settings & Diagnostics
  // ==========================================
  fastify.get('/api/settings/doh', async () => {
    return {
      provider: getDohProvider(),
      defaultProvider: DEFAULT_DOH_PROVIDER,
      session: engine.getSessionStatus(),
    };
  });

  fastify.post<{ Body: { provider?: string } }>('/api/settings/doh', async (req, reply) => {
    const rawProvider = String(req.body?.provider || '').toLowerCase() as DohProvider;
    if (!VALID_DOH_PROVIDERS.includes(rawProvider)) {
      return reply.status(400).send({
        success: false,
        message: 'Provider DNS tidak valid. Gunakan: google, cloudflare, adguard, atau system.',
      });
    }

    const saved = setDohProvider(rawProvider);
    let initError: string | null = null;
    try {
      await engine.reinitializeWithConfig();
    } catch (err: any) {
      initError = err?.message || 'Gagal memulai ulang sesi scraper';
    }

    const session = engine.getSessionStatus();
    const ok = !initError && !session.blockedRedirectDetected;
    return {
      success: ok,
      provider: saved,
      session,
      message: initError
        ? `DNS disimpan (${saved}), tetapi gagal memuat ulang sesi: ${initError}`
        : session.blockedRedirectDetected
          ? session.lastWarning || 'Pengalihan blokir ISP masih terdeteksi.'
          : `DNS-over-HTTPS (${saved}) berhasil disimpan & diterapkan!`,
    };
  });

  fastify.post<{ Body: { provider?: string; hostname?: string } }>('/api/settings/doh/test', async (req) => {
    const rawProvider = String(req.body?.provider || getDohProvider()).toLowerCase() as DohProvider;
    const provider: DohProvider = VALID_DOH_PROVIDERS.includes(rawProvider) ? rawProvider : getDohProvider();
    let targetHost = req.body?.hostname?.trim() || '';
    if (!targetHost) {
      try {
        targetHost = new URL(engine.getSessionStatus().targetUrl || 'https://z4.idlixku.com').hostname;
      } catch (_) {
        targetHost = 'z4.idlixku.com';
      }
    }
    return resolveHostViaDoh(targetHost, provider);
  });

  // ==========================================
  // SubDL Third-Party Subtitle Integration
  // ==========================================
  const cleanSubdlTitle = (rawTitle: string): { title: string; year?: number } => {
    let cleaned = String(rawTitle || '').trim();
    cleaned = cleaned.replace(/\s*[-—:]\s*S\d+\s*:?\s*E\d+.*$/i, '');
    let year: number | undefined;
    const yearMatch = cleaned.match(/[\s.(]((?:19|20)\d{2})(?:[\s.)]|$)/);
    if (yearMatch) {
      year = parseInt(yearMatch[1], 10);
      cleaned = cleaned.replace(yearMatch[0], ' ');
    }
    cleaned = cleaned
      .replace(/\b(2160p|1080p|720p|480p|4K|UHD|WEB-?DL|WEBRip|BluRay|BDRip|HDRip|DVDRip|CAM|TS|HDCAM|x264|x265|HEVC|H\.?264|H\.?265|AAC|DTS|V2|PROPER|REPACK|DKS)\b/gi, ' ')
      .replace(/[._]/g, ' ')
      .replace(/\s*-\s*$/, '')
      .replace(/\s+/g, ' ')
      .trim();
    return { title: cleaned || rawTitle.trim(), year };
  };

  const srtToWebVtt = (rawText: string): string => {
    const normalized = rawText.replace(/^\uFEFF/, '').replace(/\r\n/g, '\n');
    if (normalized.trimStart().startsWith('WEBVTT')) {
      return normalized;
    }
    return 'WEBVTT\n\n' + normalized.replace(/(\d{2}:\d{2}:\d{2}),(\d{3})/g, '$1.$2');
  };

  const extractSubtitleFromZip = (buf: Buffer, preferIndo: boolean): string | null => {
    // Locate End of Central Directory (0x06054b50)
    let eocdOffset = -1;
    const minOffset = Math.max(0, buf.length - 65557);
    for (let i = buf.length - 22; i >= minOffset; i--) {
      if (buf.readUInt32LE(i) === 0x06054b50) {
        eocdOffset = i;
        break;
      }
    }
    if (eocdOffset < 0) return null;

    const totalEntries = buf.readUInt16LE(eocdOffset + 10);
    let cdOffset = buf.readUInt32LE(eocdOffset + 16);

    const entries: Array<{
      name: string;
      method: number;
      compSize: number;
      localHeaderOffset: number;
    }> = [];

    for (let i = 0; i < totalEntries && cdOffset + 46 <= buf.length; i++) {
      if (buf.readUInt32LE(cdOffset) !== 0x02014b50) break;
      const method = buf.readUInt16LE(cdOffset + 10);
      const compSize = buf.readUInt32LE(cdOffset + 20);
      const nameLen = buf.readUInt16LE(cdOffset + 28);
      const extraLen = buf.readUInt16LE(cdOffset + 30);
      const commentLen = buf.readUInt16LE(cdOffset + 32);
      const localHeaderOffset = buf.readUInt32LE(cdOffset + 42);
      const name = buf.subarray(cdOffset + 46, cdOffset + 46 + nameLen).toString('utf-8');
      cdOffset += 46 + nameLen + extraLen + commentLen;

      if (/\.(srt|vtt)$/i.test(name) && !name.startsWith('__MACOSX/')) {
        entries.push({ name, method, compSize, localHeaderOffset });
      }
    }

    if (entries.length === 0) return null;

    const scored = entries.sort((a, b) => {
      const score = (n: string) => {
        const lower = n.toLowerCase();
        let s = lower.endsWith('.vtt') ? 1 : 2;
        if (preferIndo && /(^|[._\-\s])(id|ind|indo|indonesian)([._\-\s]|$)/.test(lower)) s += 10;
        if (!preferIndo && /(^|[._\-\s])(en|eng|english)([._\-\s]|$)/.test(lower)) s += 10;
        return s;
      };
      return score(b.name) - score(a.name);
    });

    for (const entry of scored) {
      const lho = entry.localHeaderOffset;
      if (lho + 30 > buf.length || buf.readUInt32LE(lho) !== 0x04034b50) continue;
      const lNameLen = buf.readUInt16LE(lho + 26);
      const lExtraLen = buf.readUInt16LE(lho + 28);
      const dataStart = lho + 30 + lNameLen + lExtraLen;
      const compData = buf.subarray(dataStart, dataStart + entry.compSize);
      try {
        if (entry.method === 0) {
          return compData.toString('utf-8');
        }
        if (entry.method === 8) {
          return zlib.inflateRawSync(compData).toString('utf-8');
        }
      } catch (_) {}
    }

    return null;
  };

  const fetchSubdlJson = async (url: string): Promise<{ ok: boolean; status: number; data: any }> => {
    try {
      const res = await fetch(url, {
        headers: { 'User-Agent': 'Mozilla/5.0 (IDLIX Web Player)' },
        signal: AbortSignal.timeout(12000),
      });
      const text = await res.text();
      let data: any = null;
      try {
        data = JSON.parse(text);
      } catch (_) {
        data = { status: false, error: text.slice(0, 120) };
      }
      return { ok: res.ok, status: res.status, data };
    } catch (_) {
      const browserRes = await engine.fetchViaBrowser(url);
      const text = browserRes.bodyBuffer.toString('utf-8');
      let data: any = null;
      try {
        data = JSON.parse(text);
      } catch (_) {
        data = { status: false, error: text.slice(0, 120) };
      }
      return { ok: browserRes.status >= 200 && browserRes.status < 300, status: browserRes.status, data };
    }
  };

  fastify.get('/api/settings/subdl', async () => {
    return getSubdlKeyInfo();
  });

  fastify.post<{ Body: { apiKey?: string; reset?: boolean } }>('/api/settings/subdl', async (req) => {
    if (req.body?.reset) {
      setSubdlApiKey(null);
    } else {
      setSubdlApiKey(req.body?.apiKey || '');
    }
    return { success: true, ...getSubdlKeyInfo() };
  });

  fastify.post<{ Body: { apiKey?: string } }>('/api/settings/subdl/test', async (req) => {
    const key = (req.body?.apiKey || getSubdlApiKey()).trim();
    if (!key) {
      return { ok: false, message: 'SubDL API key tidak boleh kosong', count: 0 };
    }
    const url = `https://api.subdl.com/api/v1/subtitles?api_key=${encodeURIComponent(key)}&film_name=Avatar`;
    try {
      const res = await fetchSubdlJson(url);
      if (res.ok && res.data?.status === true) {
        const count = Array.isArray(res.data?.subtitles) ? res.data.subtitles.length : 0;
        return { ok: true, message: `SubDL API Key valid & aktif! (${count} subtitle ditemukan)`, count };
      }
      if (res.status === 401 || res.status === 403) {
        return { ok: false, message: `SubDL menolak API key (HTTP ${res.status})`, count: 0 };
      }
      if (res.status === 429) {
        return { ok: false, message: 'Kuota SubDL habis (HTTP 429)', count: 0 };
      }
      return { ok: false, message: res.data?.error || `HTTP ${res.status}`, count: 0 };
    } catch (err: any) {
      return { ok: false, message: err?.message || 'Gagal menghubungi SubDL', count: 0 };
    }
  });

  fastify.get<{
    Querystring: {
      filmName?: string;
      type?: string;
      year?: string;
      season?: string;
      episode?: string;
      sdId?: string;
      languages?: string;
      raw?: string;
    };
  }>('/api/subdl/search', async (req, reply) => {
    const { filmName, type = 'movie', year, season, episode, sdId, languages = 'ID,EN', raw } = req.query;
    const apiKey = getSubdlApiKey();
    if (!apiKey) {
      return reply.status(400).send({ status: false, error: 'SubDL API key belum diatur', subtitles: [], results: [] });
    }

    const cleaned = raw === '1' ? { title: (filmName || '').trim(), year: year ? parseInt(year, 10) : undefined } : cleanSubdlTitle(filmName || '');
    const effectiveType = type === 'tv' || type === 'series' || season ? 'tv' : 'movie';
    const params = new URLSearchParams({
      api_key: apiKey,
      languages: languages.replace(/\s+/g, '') || 'ID,EN',
      type: effectiveType,
    });

    if (sdId && /^\d+$/.test(sdId)) {
      params.set('sd_id', sdId);
    } else if (cleaned.title) {
      params.set('film_name', cleaned.title);
    } else {
      return reply.status(400).send({ status: false, error: 'filmName atau sdId wajib diisi', subtitles: [], results: [] });
    }

    const effectiveYear = year && /^\d{4}$/.test(year) ? year : cleaned.year ? String(cleaned.year) : '';
    if (effectiveYear) params.set('year', effectiveYear);
    if (effectiveType === 'tv') {
      if (season && /^\d+$/.test(season)) params.set('season_number', season);
      if (episode && /^\d+$/.test(episode)) params.set('episode_number', episode);
    }

    try {
      const res = await fetchSubdlJson(`https://api.subdl.com/api/v1/subtitles?${params.toString()}`);
      if (!res.ok) {
        return reply.status(res.status).send({
          status: false,
          error: res.data?.error || `HTTP ${res.status}`,
          subtitles: [],
          results: [],
          cleanedTitle: cleaned.title,
        });
      }
      return {
        status: Boolean(res.data?.status),
        subtitles: Array.isArray(res.data?.subtitles) ? res.data.subtitles : [],
        results: Array.isArray(res.data?.results) ? res.data.results : [],
        cleanedTitle: cleaned.title,
        error: res.data?.error || null,
      };
    } catch (err: any) {
      return reply.status(502).send({
        status: false,
        error: err?.message || 'Gagal mencari subtitle di SubDL',
        subtitles: [],
        results: [],
        cleanedTitle: cleaned.title,
      });
    }
  });

  fastify.get<{ Querystring: { url?: string; lang?: string } }>('/api/subdl/download', async (req, reply) => {
    const rawUrl = (req.query.url || '').trim();
    if (!rawUrl) {
      return reply.status(400).send({ error: 'url parameter is required' });
    }

    const cleanPath = rawUrl.includes('?') ? rawUrl.substring(0, rawUrl.indexOf('?')) : rawUrl;
    const downloadUrl = cleanPath.startsWith('http')
      ? cleanPath
      : `https://dl.subdl.com${cleanPath.startsWith('/') ? '' : '/'}${cleanPath}`;

    try {
      const parsed = new URL(downloadUrl);
      if (!parsed.hostname.endsWith('subdl.com')) {
        return reply.status(400).send({ error: 'Only subdl.com subtitle URLs are allowed' });
      }
    } catch (_) {
      return reply.status(400).send({ error: 'Invalid subtitle download URL' });
    }

    const preferIndo = (req.query.lang || '').toLowerCase().startsWith('id');
    try {
      let bodyBuf: Buffer;
      try {
        const res = await fetch(downloadUrl, {
          headers: { 'User-Agent': 'Mozilla/5.0 (IDLIX Web Player)' },
          redirect: 'follow',
          signal: AbortSignal.timeout(15000),
        });
        if (!res.ok) {
          throw new Error(`HTTP ${res.status}`);
        }
        bodyBuf = Buffer.from(await res.arrayBuffer());
      } catch (_) {
        const browserRes = await engine.fetchViaBrowser(downloadUrl);
        if (browserRes.status < 200 || browserRes.status >= 300) {
          return reply.status(browserRes.status).send({ error: `SubDL download returned ${browserRes.status}` });
        }
        bodyBuf = browserRes.bodyBuffer;
      }

      let rawSubText: string | null = null;
      if (bodyBuf.length >= 2 && bodyBuf[0] === 0x50 && bodyBuf[1] === 0x4b) {
        rawSubText = extractSubtitleFromZip(bodyBuf, preferIndo);
        if (!rawSubText) {
          return reply.status(422).send({ error: 'Tidak ada file .srt/.vtt valid di dalam arsip ZIP SubDL' });
        }
      } else {
        rawSubText = bodyBuf.toString('utf-8');
      }

      reply.header('Content-Type', 'text/vtt; charset=utf-8');
      reply.header('Access-Control-Allow-Origin', '*');
      reply.header('Cache-Control', 'public, max-age=3600');
      return reply.send(srtToWebVtt(rawSubText));
    } catch (err: any) {
      return reply.status(502).send({ error: err?.message || 'Gagal mengunduh subtitle SubDL' });
    }
  });
};
