import { connect } from 'puppeteer-real-browser';
import {
  DOH_TEMPLATES,
  DohProvider,
  getDohProvider,
  isBlockedOrigin,
  resolveHostViaDoh,
} from '../services/RuntimeConfig.js';

export interface ResolvedPlaybackResult {
  title: string;
  hlsMasterUrl: string;
  subtitles: Array<{ lang: string; label: string; path: string }>;
  durationSec: number;
  videoId: string;
  viewerTier?: string;
  maxHeight?: number;
  renewalToken?: string;
  progressToken?: string;
  playbackSessionId?: string;
  claimExpiresAt?: number;
}

export class IdlixScraperEngine {
  private static instance: IdlixScraperEngine | null = null;
  private browser: any = null;
  private page: any = null;
  private isReady = false;
  private initPromise: Promise<void> | null = null;
  private configuredBaseUrl = process.env.IDLIX_BASE_URL || 'https://z4.idlixku.com';
  private baseUrl = this.configuredBaseUrl;
  private blockedRedirectDetected = false;
  private lastWarning: string | null = null;
  private authIdentifier = process.env.IDLIX_IDENTIFIER || '';
  private authPassword = process.env.IDLIX_PASSWORD || '';
  private isLoggedIn = false;
  private loggedUser: any = null;

  private constructor() {}

  public static getInstance(): IdlixScraperEngine {
    if (!IdlixScraperEngine.instance) {
      IdlixScraperEngine.instance = new IdlixScraperEngine();
    }
    return IdlixScraperEngine.instance;
  }

  public async init(): Promise<void> {
    if (this.isReady && this.page && !this.page.isClosed()) {
      return;
    }
    if (this.initPromise) {
      return this.initPromise;
    }

    this.initPromise = (async () => {
      console.log(`[ScraperEngine] Launching real-browser stealth engine for Cloudflare bypass at ${this.baseUrl}...`);

      try {
        const browserArgs = [
          '--no-sandbox',
          '--disable-setuid-sandbox',
          '--disable-dev-shm-usage',
          '--disable-gpu',
          '--no-first-run',
          '--no-zygote',
          '--ignore-certificate-errors',
          '--ignore-certificate-errors-spki-list',
          '--window-position=-32000,-32000',
          '--window-size=1280,800',
          '--lang=id-ID,id,en-US,en',
        ];

        const dohProvider = getDohProvider();
        if (dohProvider !== 'system') {
          browserArgs.push(
            '--enable-features=DnsOverHttps',
            '--dns-over-https-mode=secure',
            `--dns-over-https-templates=${DOH_TEMPLATES[dohProvider]}`
          );
          try {
            const configuredHost = new URL(this.configuredBaseUrl).hostname;
            const candidateHosts = Array.from(
              new Set([configuredHost, 'z2.idlixku.com', 'z3.idlixku.com', 'z4.idlixku.com', 'e2e.majorplay.net'])
            );
            const settled = await Promise.allSettled(
              candidateHosts.map((host) => resolveHostViaDoh(host, dohProvider))
            );
            const rules: string[] = [];
            for (const item of settled) {
              if (item.status === 'fulfilled' && item.value.ok && item.value.ips.length > 0) {
                rules.push(`MAP ${item.value.hostname} ${item.value.ips[0]}`);
              }
            }
            if (rules.length > 0) {
              browserArgs.push(`--host-resolver-rules=${rules.join(', ')}`);
              console.log(`[ScraperEngine] Applied DoH (${dohProvider}) resolver rules for ${rules.length} host(s).`);
            }
          } catch (dnsErr: any) {
            console.warn(`[ScraperEngine] DoH pre-resolve warning: ${dnsErr?.message || dnsErr}`);
          }
        }

        // Option A: puppeteer-real-browser with Xvfb virtual display on Linux VPS & SOCKS5 proxy
        const customConfig: any = {};
        const explicitChromePath = process.env.CHROME_PATH || process.env.PUPPETEER_EXECUTABLE_PATH;
        if (explicitChromePath) {
          customConfig.chromePath = explicitChromePath;
        }

        const realBrowser = await (connect as any)({
          headless: false,
          turnstile: true,
          disableXvfb: process.platform !== 'linux',
          customConfig,
          connectOption: {
            ignoreHTTPSErrors: true,
          },
          args: browserArgs,
        });

        this.browser = realBrowser.browser;
        this.page = realBrowser.page;

        // Auto-reconnect handlers when browser or page is closed
        if (this.browser && typeof this.browser.on === 'function') {
          this.browser.on('disconnected', () => {
            console.log('[ScraperEngine] Chromium disconnected. Resetting session state.');
            this.isReady = false;
            this.page = null;
            this.browser = null;
            this.isLoggedIn = false;
          });
        }

        if (this.page && typeof this.page.on === 'function') {
          this.page.on('close', () => {
            console.log('[ScraperEngine] Scraper tab closed. Resetting session state.');
            this.isReady = false;
            this.page = null;
            this.isLoggedIn = false;
          });
        }

        // Block heavy external ads only, never block challenge resources
        try {
          await this.page.setRequestInterception(true);
          this.page.on('request', (req: any) => {
            const url = req.url();
            const adBlock = ['xyzchat', 'doubleclick', 'google-analytics', 'analytics.google.com'];

            if (adBlock.some((d) => url.includes(d))) {
              req.abort();
            } else {
              req.continue();
            }
          });
        } catch (_) {}

        console.log(`[ScraperEngine] Navigating to ${this.baseUrl} to solve Cloudflare challenge...`);
        await this.page.goto(this.baseUrl, {
          waitUntil: 'domcontentloaded',
          timeout: 60000,
        });

        console.log('[ScraperEngine] Waiting for Cloudflare Turnstile verification...');
        await this.page.waitForFunction(
          () => {
            const title = document.title.toLowerCase();
            return !title.includes('just a moment') && !title.includes('attention required');
          },
          { timeout: 45000 }
        );

        console.log(`[ScraperEngine] Cloudflare challenge bypassed successfully! Page Title: "${await this.page.title()}"`);
        const pageTitle = await this.page.title().catch(() => '');
        const finalUrl = this.page.url();
        if (isBlockedOrigin(finalUrl, pageTitle)) {
          let blockedOrigin = finalUrl;
          try {
            blockedOrigin = new URL(finalUrl).origin;
          } catch (_) {}
          this.baseUrl = this.configuredBaseUrl;
          this.blockedRedirectDetected = true;
          this.lastWarning = `Terdeteksi pengalihan ISP (${blockedOrigin}). Ubah DNS-over-HTTPS di Pengaturan untuk membuka blokir.`;
          this.isReady = false;
          console.warn(`[ScraperEngine] ${this.lastWarning}`);
          return;
        }

        try {
          const detectedOrigin = new URL(finalUrl).origin;
          if (detectedOrigin && detectedOrigin.startsWith('http')) {
            console.log(`[ScraperEngine] Auto-detected active upstream IDLIX origin: ${detectedOrigin} (configured: ${this.baseUrl})`);
            this.baseUrl = detectedOrigin;
          }
        } catch (_) {}
        this.blockedRedirectDetected = false;
        this.lastWarning = null;
        this.isReady = true;

        try {
          await this.ensureAuthenticated();
        } catch (authErr: any) {
          console.warn(`[ScraperEngine] Auto-login warning: ${authErr?.message || authErr}`);
        }
      } catch (err: any) {
        console.error(`[ScraperEngine] Failed to initialize browser session: ${err?.message || err}`);
        this.isReady = false;
        if (this.browser) {
          try {
            await this.browser.close();
          } catch (_) {}
          this.browser = null;
          this.page = null;
        }
        throw err;
      } finally {
        this.initPromise = null;
      }
    })();

    return this.initPromise;
  }

  public async reinitializeWithConfig(): Promise<void> {
    if (this.initPromise) {
      try {
        await this.initPromise;
      } catch (_) {}
    }
    await this.close();
    this.baseUrl = this.configuredBaseUrl;
    this.blockedRedirectDetected = false;
    this.lastWarning = null;
    this.isLoggedIn = false;
    this.loggedUser = null;
    await this.init();
  }

  public getSessionStatus(): {
    isReady: boolean;
    targetUrl: string;
    isLoggedIn: boolean;
    dohProvider: DohProvider;
    blockedRedirectDetected: boolean;
    lastWarning: string | null;
  } {
    return {
      isReady: this.isReady && this.page !== null && !this.page.isClosed(),
      targetUrl: this.baseUrl,
      isLoggedIn: this.isLoggedIn,
      dohProvider: getDohProvider(),
      blockedRedirectDetected: this.blockedRedirectDetected,
      lastWarning: this.lastWarning,
    };
  }

  public extractDidFromGateToken(gateToken: string): string | undefined {
    try {
      const rawP0 = gateToken.split('.')[0];
      if (!rawP0) return undefined;
      const decodedP0 = Buffer.from(rawP0, 'base64url').toString('utf-8');
      const didMatch = /"owner":"d:([^"]+)"/.exec(decodedP0);
      return didMatch?.[1] || undefined;
    } catch (_) {
      return undefined;
    }
  }

  public async setDidCookie(did?: string): Promise<void> {
    if (!did) return;
    await this.init();
    if (!this.page || this.page.isClosed()) return;
    try {
      const target = new URL(this.baseUrl);
      if (typeof this.page.setCookie === 'function') {
        await this.page.setCookie({
          name: 'did',
          value: did,
          domain: target.hostname,
          path: '/',
          secure: target.protocol === 'https:',
        });
      } else {
        await this.page.evaluate(
          (cookieVal: string, isSecure: boolean) => {
            document.cookie = `did=${cookieVal}; path=/${isSecure ? '; Secure' : ''}`;
          },
          did,
          target.protocol === 'https:'
        );
      }
    } catch (err: any) {
      console.warn(`[ScraperEngine] Failed to set did cookie: ${err?.message || err}`);
    }
  }

  public async ensureAuthenticated(force = false): Promise<boolean> {
    if (this.isLoggedIn && !force) {
      return true;
    }
    const ident = process.env.IDLIX_IDENTIFIER || this.authIdentifier;
    const pass = process.env.IDLIX_PASSWORD || this.authPassword;
    if (!ident || !pass) {
      console.warn('[ScraperEngine] Missing IDLIX_IDENTIFIER or IDLIX_PASSWORD in environment config');
      return false;
    }

    try {
      console.log(`[ScraperEngine] Authenticating with IDLIX user account (${ident})...`);
      const result = await this.executeFetch('/api/auth/login', {
        method: 'POST',
        body: {
          identifier: ident,
          password: pass,
          replaceExistingSessions: true,
        },
      });

      if (result.status === 200 && result.data?.user) {
        const p = result.data.user.plan;
        const planLabel = typeof p === 'object' && p !== null ? (p.name || p.type || p.slug || 'free') : (p || 'free');
        console.log(`[ScraperEngine] Successfully logged in as: ${result.data.user.username || result.data.user.email} (tier: ${planLabel})`);
        this.isLoggedIn = true;
        this.loggedUser = result.data.user;
        return true;
      } else {
        console.warn(`[ScraperEngine] Authentication response: status ${result.status}`, result.data);
        this.isLoggedIn = false;
        this.loggedUser = null;
        return false;
      }
    } catch (err: any) {
      console.error(`[ScraperEngine] Authentication error: ${err?.message || err}`);
      this.isLoggedIn = false;
      this.loggedUser = null;
      return false;
    }
  }

  public async loginWithCredentials(
    ident: string,
    pass: string,
    replaceExistingSessions = false,
    clientFp?: string
  ): Promise<{
    httpStatus: number;
    success: boolean;
    message: string;
    user?: any;
    status: string;
    error?: string;
    code?: string;
    limit?: number;
    currentCount?: number;
    retryAfter?: number;
  }> {
    this.authIdentifier = ident.trim();
    this.authPassword = pass.trim();
    process.env.IDLIX_IDENTIFIER = this.authIdentifier;
    process.env.IDLIX_PASSWORD = this.authPassword;

    try {
      console.log(`[ScraperEngine] User login attempt with account: ${this.authIdentifier}`);
      const payload: Record<string, any> = {
        identifier: this.authIdentifier,
        password: this.authPassword,
      };
      if (replaceExistingSessions === true) {
        payload.replaceExistingSessions = true;
      }

      const authHeaders: Record<string, string> = {
        'X-Client-Version': '1.9.0',
      };
      if (clientFp && clientFp.trim()) {
        authHeaders['X-Client-Fp'] = clientFp.trim();
      }

      const result = await this.executeFetch('/api/auth/login', {
        method: 'POST',
        body: payload,
        headers: authHeaders,
      });

      if (result.status >= 200 && result.status < 300) {
        let user = result.data?.user || null;
        if (!user) {
          try {
            const meRes = await this.executeFetch('/api/auth/me', {
              headers: { 'X-Client-Version': '1.9.0' },
            });
            if (meRes.status >= 200 && meRes.status < 300 && meRes.data?.user) {
              user = meRes.data.user;
            }
          } catch (_) {}
        }

        if (user || result.data?.token || result.data?.success !== false) {
          this.isLoggedIn = true;
          this.loggedUser = user || {
            email: this.authIdentifier,
            username: this.authIdentifier.split('@')[0],
          };
          console.log(`[ScraperEngine] Login success for ${this.authIdentifier}`);
          return {
            httpStatus: 200,
            success: true,
            message: 'Berhasil masuk',
            status: 'Berhasil terhubung',
            user: this.loggedUser,
          };
        }
      }

      this.isLoggedIn = false;
      this.loggedUser = null;
      const errMsg =
        result.data?.error ||
        result.data?.message ||
        (result.status === 401 ? 'Email atau kata sandi tidak sesuai' : `Gagal masuk (${result.status})`);
      return {
        httpStatus: result.status || 401,
        success: false,
        message: errMsg,
        error: errMsg,
        code: result.data?.code,
        limit: result.data?.limit,
        currentCount: result.data?.currentCount,
        retryAfter: result.data?.retryAfter,
        status: 'Gagal terhubung',
      };
    } catch (err: any) {
      this.isLoggedIn = false;
      this.loggedUser = null;
      const errMsg = err?.message || 'Gagal menghubungi server autentikasi IDLIX';
      return {
        httpStatus: 500,
        success: false,
        message: errMsg,
        error: errMsg,
        status: 'Gagal terhubung',
      };
    }
  }

  public async getAuthMe(): Promise<{ status: number; data: any }> {
    const result = await this.executeFetch('/api/auth/me', {
      headers: { 'X-Client-Version': '1.9.0' },
    });
    if (result.status >= 200 && result.status < 300 && result.data?.user) {
      this.isLoggedIn = true;
      this.loggedUser = result.data.user;
    } else if (result.status === 401) {
      this.isLoggedIn = false;
      this.loggedUser = null;
    }
    return result;
  }

  public async refreshAuthSession(bootstrap = '0'): Promise<{ status: number; data: any }> {
    const result = await this.executeFetch(`/api/auth/refresh?bootstrap=${encodeURIComponent(bootstrap)}`, {
      method: 'POST',
      body: {},
      headers: { 'X-Client-Version': '1.9.0' },
    });
    if (result.status === 401) {
      this.isLoggedIn = false;
      this.loggedUser = null;
    }
    return result;
  }

  public async logoutWithScope(scope: 'local' | 'everywhere' = 'local'): Promise<{ status: number; success: boolean; message: string; data?: any }> {
    let upstreamStatus = 200;
    let upstreamData: any = null;
    try {
      const res = await this.executeFetch('/api/auth/logout', {
        method: 'POST',
        body: { scope },
        headers: { 'X-Client-Version': '1.9.0' },
      });
      upstreamStatus = res.status;
      upstreamData = res.data;
    } catch (_) {}

    this.isLoggedIn = false;
    this.loggedUser = null;
    this.authIdentifier = '';
    this.authPassword = '';
    delete process.env.IDLIX_IDENTIFIER;
    delete process.env.IDLIX_PASSWORD;

    return {
      status: upstreamStatus,
      success: true,
      message: 'Berhasil keluar',
      data: upstreamData,
    };
  }

  public async getAuthSessions(): Promise<{ status: number; data: any }> {
    return this.executeFetch('/api/auth/sessions', {
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async revokeAuthSession(sessionHandle: string): Promise<{ status: number; data: any }> {
    return this.executeFetch('/api/auth/sessions/revoke', {
      method: 'POST',
      body: { sessionHandle },
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async logoutOtherAuthSessions(): Promise<{ status: number; data: any }> {
    return this.executeFetch('/api/auth/sessions/logout-others', {
      method: 'POST',
      body: {},
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async getWatchProgress(): Promise<{ status: number; data: any }> {
    return this.executeFetch('/api/watch-progress', {
      method: 'GET',
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async getItemWatchProgress(contentType: string, contentId: string): Promise<{ status: number; data: any }> {
    return this.executeFetch(`/api/watch-progress/${encodeURIComponent(contentType)}/${encodeURIComponent(contentId)}`, {
      method: 'GET',
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async updateWatchProgress(body: any): Promise<{ status: number; data: any }> {
    return this.executeFetch('/api/watch-progress', {
      method: 'PATCH',
      body,
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async dismissWatchProgress(contentType: string, contentId: string): Promise<{ status: number; data: any }> {
    return this.executeFetch(`/api/watch-progress/${encodeURIComponent(contentType)}/${encodeURIComponent(contentId)}`, {
      method: 'DELETE',
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async clearWatchHistory(): Promise<{ status: number; data: any }> {
    return this.executeFetch('/api/auth/me/watch-history', {
      method: 'DELETE',
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async refreshPlaybackClaim(body: any): Promise<{ status: number; data: any }> {
    return this.executeFetch('/api/watch/session/refresh-claim', {
      method: 'POST',
      body,
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async getWatchRecommendations(): Promise<{ status: number; data: any }> {
    return this.executeFetch('/api/watch-progress/recommendations', {
      method: 'GET',
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async getUserWatchlist(username: string, page = 1, limit = 40): Promise<{ status: number; data: any }> {
    return this.executeFetch(
      `/api/users/${encodeURIComponent(username.toLowerCase())}/watchlist?page=${page}&limit=${limit}`,
      {
        method: 'GET',
        headers: { 'X-Client-Version': '1.9.0' },
      }
    );
  }

  public async addToWatchlist(body: any): Promise<{ status: number; data: any }> {
    return this.executeFetch('/api/watchlist', {
      method: 'POST',
      body,
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async removeFromWatchlist(body: any): Promise<{ status: number; data: any }> {
    return this.executeFetch('/api/watchlist', {
      method: 'DELETE',
      body,
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async getHomepage(view = 'web-v1'): Promise<{ status: number; data: any }> {
    return this.executeFetch(`/api/homepage?view=${encodeURIComponent(view)}`, {
      method: 'GET',
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async getTrendingRanks(): Promise<{ status: number; data: any }> {
    return this.executeFetch('/api/trending/ranks', {
      method: 'GET',
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async getViewingProfiles(): Promise<{ status: number; data: any }> {
    return this.executeFetch('/api/viewing-profiles', {
      method: 'GET',
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async selectViewingProfile(body: any): Promise<{ status: number; data: any }> {
    return this.executeFetch('/api/viewing-profiles/select', {
      method: 'POST',
      body,
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async getUserSignals(): Promise<{ status: number; data: any }> {
    return this.executeFetch('/api/me/signals', {
      method: 'GET',
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async getNotifications(limit = 25, filter = 'all'): Promise<{ status: number; data: any }> {
    return this.executeFetch(`/api/notifications?limit=${limit}&filter=${encodeURIComponent(filter)}`, {
      method: 'GET',
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async markNotificationRead(id: string): Promise<{ status: number; data: any }> {
    return this.executeFetch(`/api/notifications/${encodeURIComponent(id)}/read`, {
      method: 'POST',
      body: {},
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async markAllNotificationsRead(): Promise<{ status: number; data: any }> {
    return this.executeFetch('/api/notifications/read-all', {
      method: 'POST',
      body: {},
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public async dismissNotification(id: string): Promise<{ status: number; data: any }> {
    return this.executeFetch(`/api/notifications/${encodeURIComponent(id)}`, {
      method: 'DELETE',
      headers: { 'X-Client-Version': '1.9.0' },
    });
  }

  public getAuthStatus() {
    return {
      success: true,
      isLoggedIn: this.isLoggedIn,
      status: this.isLoggedIn ? 'Berhasil terhubung' : 'Belum terhubung',
      identifier: this.authIdentifier,
      user: this.loggedUser || (this.isLoggedIn ? { email: this.authIdentifier, username: this.authIdentifier.split('@')[0] } : null),
      serverUrl: this.baseUrl,
    };
  }

  public async logout(): Promise<{ success: boolean; message: string }> {
    this.isLoggedIn = false;
    this.loggedUser = null;
    this.authIdentifier = '';
    this.authPassword = '';
    delete process.env.IDLIX_IDENTIFIER;
    delete process.env.IDLIX_PASSWORD;
    return {
      success: true,
      message: 'Berhasil keluar',
    };
  }

  public async executeFetch<T = any>(
    endpoint: string,
    options: {
      method?: 'GET' | 'POST' | 'PATCH' | 'DELETE';
      body?: any;
      headers?: Record<string, string>;
      timeoutMs?: number;
      retryOnCf?: boolean;
    } = {}
  ): Promise<{ status: number; data: T }> {
    await this.init();

    if (!this.page || this.page.isClosed()) {
      throw new Error('Browser page session is closed');
    }

    const { method = 'GET', body, headers = {}, retryOnCf = true } = options;
    const sanitizedHeaders: Record<string, string> = {};
    for (const [key, value] of Object.entries(headers)) {
      if (key.toLowerCase() !== 'cookie') {
        sanitizedHeaders[key] = value;
      }
    }
    let url = endpoint;
    if (endpoint.startsWith('http')) {
      try {
        const parsed = new URL(endpoint);
        if (parsed.hostname.includes('idlix')) {
          url = `${this.baseUrl}${parsed.pathname}${parsed.search}`;
        }
      } catch (_) {}
    } else {
      url = `${this.baseUrl}${endpoint.startsWith('/') ? '' : '/'}${endpoint}`;
    }

    try {
      const result = await this.page.evaluate(
        async (
          fetchUrl: string,
          fetchMethod: string,
          fetchBody: any,
          fetchHeaders: Record<string, string>
        ) => {
          try {
            const res = await fetch(fetchUrl, {
              method: fetchMethod,
              credentials: 'include',
              headers: {
                Accept: 'application/json, text/plain, */*',
                'Content-Type': 'application/json',
                ...fetchHeaders,
              },
              body: fetchBody ? JSON.stringify(fetchBody) : undefined,
            });

            const text = await res.text();
            let parsedData = null;
            try {
              parsedData = JSON.parse(text);
            } catch (_) {
              parsedData = text;
            }

            return {
              status: res.status,
              data: parsedData,
              error: null,
            };
          } catch (e: any) {
            return {
              status: 500,
              data: null,
              error: e?.message || 'In-browser fetch error',
            };
          }
        },
        url,
        method,
        body,
        sanitizedHeaders
      );

      if (result.error) {
        throw new Error(result.error);
      }

      // If Cloudflare returns 403 interstitial, reset session and retry once
      if (
        result.status === 403 &&
        typeof result.data === 'string' &&
        (result.data.includes('Just a moment') ||
          result.data.includes('cf-mitigated') ||
          result.data.includes('challenges.cloudflare.com'))
      ) {
        console.warn(`[ScraperEngine] Received Cloudflare 403 challenge for ${url}. Invalidating scraper session.`);
        this.isReady = false;
        this.page = null;
        if (retryOnCf) {
          console.log(`[ScraperEngine] Re-initializing session and retrying ${url}...`);
          await this.init();
          return this.executeFetch<T>(endpoint, { ...options, retryOnCf: false });
        }
      }

      // If upstream session is expired or revoked (401 Unauthorized), reset logged-in state
      if (
        result.status === 401 ||
        (result.data && typeof result.data === 'object' && result.data.error?.includes('Access token required'))
      ) {
        console.warn(`[ScraperEngine] Upstream returned 401 Unauthorized for ${url}. Invalidating user session.`);
        this.isLoggedIn = false;
      }

      return { status: result.status, data: result.data };
    } catch (err: any) {
      console.warn(`[ScraperEngine] Request failed for ${url}: ${err?.message}`);
      // If session might be stale or blocked, trigger re-init in background
      if (err?.message?.includes('Target closed') || err?.message?.includes('Session closed')) {
        this.isReady = false;
        this.page = null;
      }
      throw err;
    }
  }

  /**
   * Redeems a playback claim against Majorplay CDN or IDLIX endpoint.
   * Uses Node-side fetch for external CDN hosts so Referer/Origin headers are sent reliably without browser CORS limits.
   */
  public async redeemPlaybackUrl(
    redeemUrl: string,
    claim: string,
    mode = 'browser'
  ): Promise<{ status: number; data: any }> {
    let isExternalHost = false;
    if (redeemUrl.startsWith('http://') || redeemUrl.startsWith('https://')) {
      try {
        isExternalHost = new URL(redeemUrl).origin !== new URL(this.baseUrl).origin;
      } catch (_) {}
    }

    if (isExternalHost) {
      try {
        const res = await fetch(redeemUrl, {
          method: 'POST',
          headers: {
            Accept: 'application/json, text/plain, */*',
            'Content-Type': 'application/json',
            Referer: `${this.baseUrl}/`,
            Origin: this.baseUrl,
            'User-Agent':
              'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36',
          },
          body: JSON.stringify({ claim, mode }),
          signal: AbortSignal.timeout(20000),
        });

        const text = await res.text();
        let data: any = null;
        try {
          data = JSON.parse(text);
        } catch (_) {
          data = text;
        }

        if (res.ok && data?.url) {
          return { status: res.status, data };
        }
        console.warn(
          `[ScraperEngine] Node-side redeem returned status ${res.status} for ${redeemUrl}, falling back to browser fetch`
        );
      } catch (err: any) {
        console.warn(`[ScraperEngine] Node-side redeem failed (${err?.message}), falling back to browser fetch`);
      }
    }

    return this.executeFetch(redeemUrl, {
      method: 'POST',
      body: { claim, mode },
      headers: {
        Referer: `${this.baseUrl}/`,
        Origin: this.baseUrl,
      },
    });
  }

  /**
   * Fetches a remote resource (HLS playlist, segment, or subtitle) through the active Chromium page.
   * Used as a fallback when Node's fetch() hits TLS/SNI resets (e.g. ECONNRESET) from ISP filtering.
   */
  public async fetchViaBrowser(
    targetUrl: string,
    options: { range?: string } = {}
  ): Promise<{
    status: number;
    contentType: string;
    finalUrl: string;
    contentRange?: string;
    acceptRanges?: string;
    bodyBuffer: Buffer;
  }> {
    await this.init();
    if (!this.page || this.page.isClosed()) {
      throw new Error('Browser session is not ready for proxy fallback');
    }

    const result = await this.page.evaluate(
      async (url: string, rangeHeader: string) => {
        const headers: Record<string, string> = {};
        if (rangeHeader) {
          headers.Range = rangeHeader;
        }
        const res = await fetch(url, {
          method: 'GET',
          credentials: 'omit',
          headers: Object.keys(headers).length > 0 ? headers : undefined,
        });
        const bytes = new Uint8Array(await res.arrayBuffer());
        const chunkSize = 0x8000;
        let binary = '';
        for (let i = 0; i < bytes.length; i += chunkSize) {
          binary += String.fromCharCode(...bytes.subarray(i, i + chunkSize));
        }
        return {
          status: res.status,
          contentType: res.headers.get('content-type') || '',
          finalUrl: res.url || url,
          contentRange: res.headers.get('content-range') || '',
          acceptRanges: res.headers.get('accept-ranges') || '',
          base64: btoa(binary),
        };
      },
      targetUrl,
      options.range || ''
    );

    return {
      status: result.status,
      contentType: result.contentType,
      finalUrl: result.finalUrl,
      contentRange: result.contentRange || undefined,
      acceptRanges: result.acceptRanges || undefined,
      bodyBuffer: Buffer.from(result.base64, 'base64'),
    };
  }

  /**
   * Resolves complete HLS playback in a single call for high performance
   */
  public async resolvePlayback(
    contentType: string,
    contentId: string,
    contentTitle?: string,
    slug?: string
  ): Promise<ResolvedPlaybackResult> {
    await this.init();
    await this.ensureAuthenticated();

    let targetType = contentType;
    let targetId = contentId;

    // Handle series: if tv_series or series is requested, resolve first episode of season 1
    if (contentType === 'tv_series' || contentType === 'series') {
      const seriesIdentifier = slug || contentId;
      let seriesRes = await this.executeFetch(`/api/series/${seriesIdentifier}`);
      if (seriesRes.status !== 200 && slug && slug !== contentId) {
        seriesRes = await this.executeFetch(`/api/series/${contentId}`);
      }
      const series = seriesRes.data?.data || seriesRes.data;
      const firstEp =
        series?.defaultSeason?.episodes?.[0] ||
        series?.seasons?.[0]?.episodes?.[0] ||
        (series?.seasons?.[0] && series?.slug
          ? (await this.executeFetch(`/api/series/${series.slug}/season/${series.seasons[0].seasonNumber}/episode/1`)).data?.episode
          : null);

      if (firstEp?.id) {
        targetType = 'episode';
        targetId = firstEp.id;
      } else {
        throw new Error('No episodes available for this series');
      }
    }

    // Steps 1-3 wrapped in a 2-pass loop so session re-auth fetches a fresh play-info & gateToken
    let claimRes: any = null;
    let lastClaimStatus = 0;
    let lastClaimDetail = '';

    for (let sessionPass = 0; sessionPass < 2; sessionPass++) {
      // Step 1: Get play-info (gateToken + countdown)
      let playInfoRes = await this.executeFetch(`/api/watch/play-info/${targetType}/${targetId}`);
      if (playInfoRes.status === 401 || playInfoRes.status === 403) {
        console.warn(`[ScraperEngine] play-info returned ${playInfoRes.status}, re-authenticating...`);
        await this.ensureAuthenticated(true);
        playInfoRes = await this.executeFetch(`/api/watch/play-info/${targetType}/${targetId}`);
      }
      const playInfo = playInfoRes.data;
      if (!playInfo?.gateToken) {
        const errDetail = playInfo?.error || playInfo?.message || `status ${playInfoRes.status}`;
        throw new Error(`Failed to obtain playback gate token from provider (${errDetail})`);
      }

      // Extract device ID (did) from gateToken payload and set it in Chromium cookie jar
      const did = this.extractDidFromGateToken(playInfo.gateToken);
      if (did) {
        await this.setDidCookie(did);
      }

      // Step 2: Handle unlock countdown
      const serverNow = playInfo.serverNow || Date.now();
      const unlockAt = playInfo.unlockAt || serverNow + 15000;
      const waitMs = Math.max(0, unlockAt - serverNow);

      if (waitMs > 0) {
        console.log(`[ScraperEngine] Synchronizing with provider countdown (${Math.round(waitMs / 1000)}s)...`);
        await new Promise((resolve) => setTimeout(resolve, Math.min(waitMs + 500, 45000)));
      }

      // Step 3: Claim session
      let needsFreshSession = false;
      for (let attempt = 1; attempt <= 15; attempt++) {
        try {
          const claimResp = await this.executeFetch('/api/watch/session/claim', {
            method: 'POST',
            body: { gateToken: playInfo.gateToken },
          });

          lastClaimStatus = claimResp.status;
          const respDetail =
            claimResp.data && typeof claimResp.data === 'object'
              ? claimResp.data.error || claimResp.data.message || claimResp.data.kind || ''
              : typeof claimResp.data === 'string'
                ? claimResp.data.slice(0, 120)
                : '';

          if (claimResp.status === 403 || claimResp.status === 401) {
            lastClaimDetail = respDetail || `HTTP ${claimResp.status}`;
            console.warn(`[ScraperEngine] Claim received status ${claimResp.status} (pass ${sessionPass + 1}, attempt ${attempt}), refreshing user session...`);
            this.isLoggedIn = false;
            await this.ensureAuthenticated(true);
            if (sessionPass === 0) {
              needsFreshSession = true;
              break;
            }
          }

          if (claimResp.data?.claim && (!claimResp.data?.kind || claimResp.data?.kind === 'pentos')) {
            claimRes = claimResp.data;
            break;
          }

          if (respDetail) {
            lastClaimDetail = respDetail;
          } else if (claimResp.status !== 200) {
            lastClaimDetail = `HTTP ${claimResp.status}`;
          }

          if (attempt === 1 || attempt === 15) {
            console.warn(`[ScraperEngine] Claim not ready (pass ${sessionPass + 1}, attempt ${attempt}/15): status=${claimResp.status}, detail=${lastClaimDetail || 'empty response'}`);
          }
        } catch (err: any) {
          lastClaimDetail = err?.message || 'claim request error';
          if (attempt === 1 || attempt === 15) {
            console.warn(`[ScraperEngine] Claim error (pass ${sessionPass + 1}, attempt ${attempt}/15): ${lastClaimDetail}`);
          }
        }
        await new Promise((r) => setTimeout(r, 600));
      }

      if (claimRes?.claim) {
        break;
      }
      if (!needsFreshSession) {
        break;
      }
    }

    if (!claimRes?.claim) {
      throw new Error(
        `Failed to claim playback session from provider (${lastClaimDetail || `status ${lastClaimStatus || 'unknown'}`})`
      );
    }

    // Step 4: Redeem HLS master playlist from Majorplay CDN / Idlix session redeem
    const rawRedeemUrl = claimRes.redeemUrl || '/api/watch/session/redeem';
    const redeemUrl = rawRedeemUrl.startsWith('http')
      ? rawRedeemUrl
      : rawRedeemUrl.startsWith('/api/')
        ? rawRedeemUrl
        : `/api${rawRedeemUrl.startsWith('/') ? '' : '/'}${rawRedeemUrl}`;

    const redeemResp = await this.redeemPlaybackUrl(redeemUrl, claimRes.claim, 'browser');
    const redeemData = redeemResp.data;
    if (!redeemData?.url) {
      const errDetail = redeemData?.error || redeemData?.message || `status ${redeemResp.status}`;
      throw new Error(`Failed to redeem HLS master playlist URL (${errDetail})`);
    }

    return {
      title: claimRes.title || contentTitle || 'Video',
      hlsMasterUrl: redeemData.url,
      subtitles: Array.isArray(redeemData.subtitles) ? redeemData.subtitles : [],
      durationSec: claimRes.durationSec || 0,
      videoId: claimRes.videoId || '',
      viewerTier: claimRes.viewerTier || 'guest',
      maxHeight: claimRes.maxHeight || 720,
      renewalToken: claimRes.renewalToken || '',
      progressToken: claimRes.progressToken || '',
      playbackSessionId: claimRes.playbackSessionId || '',
      claimExpiresAt: claimRes.claimExpiresAt || 0,
    };
  }

  public async close(): Promise<void> {
    if (this.browser) {
      await this.browser.close();
      this.browser = null;
      this.page = null;
      this.isReady = false;
    }
  }
}
