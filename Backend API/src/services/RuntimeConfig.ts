import dns from 'node:dns';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

export type DohProvider = 'google' | 'cloudflare' | 'adguard' | 'system';

export const DEFAULT_DOH_PROVIDER: DohProvider = 'google';
export const VALID_DOH_PROVIDERS: readonly DohProvider[] = ['google', 'cloudflare', 'adguard', 'system'];
export const DEFAULT_SUBDL_API_KEY =
  process.env.SUBDL_API_KEY || 'subdl__VuGBV3ExlH8tW68l4wVEIsk6Mfnaxq1_FiONFN8Yg0';

export const DOH_TEMPLATES: Record<Exclude<DohProvider, 'system'>, string> = {
  google: 'https://dns.google/dns-query',
  cloudflare: 'https://cloudflare-dns.com/dns-query',
  adguard: 'https://dns.adguard-dns.com/dns-query',
};

interface PersistedConfig {
  dohProvider?: DohProvider;
  subdlApiKey?: string;
}

const BLOCK_KEYWORDS = [
  'internet-positif',
  'internetpositif',
  'trustpositif',
  'kominfo',
  'nawala',
  'uzone',
  'blockpage',
  'lamanlabuh',
  'mercusuar',
  'positif.telkomsel',
  'aduankonten',
];

const BLOCKED_IPV4 = new Set(['0.0.0.0', '127.0.0.1', '36.86.63.185']);
const IPV4_REGEX = /^\d{1,3}(\.\d{1,3}){3}$/;

function resolveConfigFilePath(): string {
  const candidates = [
    path.resolve(process.cwd(), '.runtime-config.json'),
    path.resolve(process.cwd(), 'Backend API/.runtime-config.json'),
    path.resolve(__dirname, '../../.runtime-config.json'),
  ];
  for (const p of candidates) {
    if (fs.existsSync(p)) return p;
  }
  const backendDir = fs.existsSync(path.resolve(process.cwd(), 'Backend API/package.json'))
    ? path.resolve(process.cwd(), 'Backend API')
    : path.resolve(__dirname, '../../');
  return path.join(backendDir, '.runtime-config.json');
}

function readConfig(): PersistedConfig {
  try {
    const filePath = resolveConfigFilePath();
    if (!fs.existsSync(filePath)) return {};
    const raw = fs.readFileSync(filePath, 'utf-8');
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === 'object' ? parsed : {};
  } catch (_) {
    return {};
  }
}

function writeConfig(next: PersistedConfig): void {
  try {
    const filePath = resolveConfigFilePath();
    fs.writeFileSync(filePath, JSON.stringify(next, null, 2), 'utf-8');
  } catch (err: any) {
    console.warn(`[RuntimeConfig] Failed to save config: ${err?.message || err}`);
  }
}

export function getDohProvider(): DohProvider {
  const cfg = readConfig();
  if (cfg.dohProvider && VALID_DOH_PROVIDERS.includes(cfg.dohProvider)) {
    return cfg.dohProvider;
  }
  const envVal = (process.env.IDLIX_DOH_PROVIDER || '').toLowerCase() as DohProvider;
  if (VALID_DOH_PROVIDERS.includes(envVal)) {
    return envVal;
  }
  return DEFAULT_DOH_PROVIDER;
}

export function setDohProvider(provider: DohProvider): DohProvider {
  const normalized: DohProvider = VALID_DOH_PROVIDERS.includes(provider) ? provider : DEFAULT_DOH_PROVIDER;
  const cfg = readConfig();
  cfg.dohProvider = normalized;
  writeConfig(cfg);
  return normalized;
}

export function getSubdlApiKey(): string {
  const cfg = readConfig();
  if (cfg.subdlApiKey && cfg.subdlApiKey.trim()) {
    return cfg.subdlApiKey.trim();
  }
  return DEFAULT_SUBDL_API_KEY;
}

export function setSubdlApiKey(key: string | null | undefined): void {
  const cfg = readConfig();
  if (!key || !key.trim()) {
    delete cfg.subdlApiKey;
  } else {
    cfg.subdlApiKey = key.trim();
  }
  writeConfig(cfg);
}

export function getSubdlKeyInfo(): { hasCustomKey: boolean; isDefault: boolean; maskedKey: string } {
  const cfg = readConfig();
  const hasCustomKey = Boolean(cfg.subdlApiKey && cfg.subdlApiKey.trim());
  const activeKey = hasCustomKey ? cfg.subdlApiKey!.trim() : DEFAULT_SUBDL_API_KEY;
  const maskedKey =
    activeKey.length > 10
      ? `${activeKey.slice(0, 6)}...${activeKey.slice(-4)}`
      : activeKey
        ? '****'
        : '';
  return {
    hasCustomKey,
    isDefault: !hasCustomKey,
    maskedKey,
  };
}

export function isBlockedOrigin(urlOrHost: string, pageTitle?: string): boolean {
  const haystack = `${urlOrHost || ''} ${pageTitle || ''}`.toLowerCase();
  return BLOCK_KEYWORDS.some((kw) => haystack.includes(kw));
}

function isValidPublicIpv4(ip: string): boolean {
  if (!IPV4_REGEX.test(ip) || BLOCKED_IPV4.has(ip)) return false;
  const parts = ip.split('.').map((n) => parseInt(n, 10));
  return parts.every((n) => n >= 0 && n <= 255);
}

export async function resolveHostViaDoh(
  hostname: string,
  provider?: DohProvider
): Promise<{
  ok: boolean;
  provider: DohProvider;
  hostname: string;
  ips: string[];
  durationMs: number;
  error?: string;
}> {
  const activeProvider: DohProvider =
    provider && VALID_DOH_PROVIDERS.includes(provider) ? provider : getDohProvider();
  const cleanHost = (hostname || '').trim().replace(/^https?:\/\//i, '').split('/')[0] || 'z3.idlixku.com';
  const start = Date.now();

  try {
    if (activeProvider === 'system') {
      const records = await dns.promises.lookup(cleanHost, { family: 4, all: true });
      const ips = [...new Set(records.map((r) => r.address).filter(isValidPublicIpv4))];
      return {
        ok: ips.length > 0,
        provider: activeProvider,
        hostname: cleanHost,
        ips,
        durationMs: Date.now() - start,
        error: ips.length === 0 ? 'Tidak ada IPv4 valid dari DNS sistem' : undefined,
      };
    }

    const endpoint =
      activeProvider === 'google'
        ? `https://dns.google/resolve?name=${encodeURIComponent(cleanHost)}&type=A`
        : activeProvider === 'cloudflare'
          ? `https://1.1.1.1/dns-query?name=${encodeURIComponent(cleanHost)}&type=A`
          : `https://dns.adguard-dns.com/resolve?name=${encodeURIComponent(cleanHost)}&type=A`;

    const res = await fetch(endpoint, {
      headers: { Accept: 'application/dns-json' },
      signal: AbortSignal.timeout(8000),
    });

    if (!res.ok) {
      throw new Error(`HTTP ${res.status}`);
    }

    const json: any = await res.json();
    const answers = Array.isArray(json?.Answer) ? json.Answer : [];
    const ips = [
      ...new Set(
        answers
          .filter((a: any) => a?.type === 1 && typeof a?.data === 'string')
          .map((a: any) => a.data.trim())
          .filter(isValidPublicIpv4)
      ),
    ] as string[];

    return {
      ok: ips.length > 0,
      provider: activeProvider,
      hostname: cleanHost,
      ips,
      durationMs: Date.now() - start,
      error: ips.length === 0 ? 'Tidak ada alamat IPv4 valid ditemukan' : undefined,
    };
  } catch (err: any) {
    return {
      ok: false,
      provider: activeProvider,
      hostname: cleanHost,
      ips: [],
      durationMs: Date.now() - start,
      error: err?.message || 'Gagal melakukan lookup DNS',
    };
  }
}
