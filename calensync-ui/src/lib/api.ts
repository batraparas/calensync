import { buildCurl } from '../utils/export';

export interface ApiResult {
  id: string;
  timestamp: string;
  method: string;
  path: string;
  status: number;
  ms: number;
  etag: string;
  correlationId: string;
  data: unknown;
  title: string;
  curl: string;
}

export interface ApiConfig {
  baseUrl: string;
  tenantId: string;
  adminKey: string;
}

export const PRESET_DATASETS = [
  { key: 'TARGET2-EUR', label: 'TARGET2 (EUR)' },
  { key: 'RBI-INR', label: 'RBI (INR)' },
  { key: 'CC-US', label: 'United States' },
  { key: 'CC-DE', label: 'Germany' },
  { key: 'CC-GB', label: 'United Kingdom' },
  { key: 'CC-IN', label: 'India' },
  { key: 'CC-JP', label: 'Japan' },
  { key: 'CC-FR', label: 'France' },
  { key: 'CC-CA', label: 'Canada' },
  { key: 'CC-AU', label: 'Australia' },
  { key: 'CC-SG', label: 'Singapore' },
];

export interface DayWindowResponse {
  date: string;
  open: boolean;
  dayType: 'BUSINESS_DAY' | 'HALF_DAY' | 'HOLIDAY' | 'WEEKEND';
  effectiveCutOff: string | null;
  note: string | null;
}

export function getBaseUrl(config: ApiConfig): string {
  return config.baseUrl.trim().replace(/\/+$/, '');
}

export function getTenantHeaders(config: ApiConfig): Record<string, string> {
  return { 'X-Tenant-Id': config.tenantId.trim() || 'default' };
}

export async function callCalenSync(
  config: ApiConfig,
  title: string,
  method: string,
  path: string,
  opts?: { admin?: boolean; body?: string; extraHeaders?: Record<string, string>; signal?: AbortSignal },
): Promise<ApiResult> {
  const base = getBaseUrl(config);
  const hdrs: Record<string, string> = {
    ...getTenantHeaders(config),
    ...(opts?.extraHeaders || {}),
  };
  if (opts?.admin && config.adminKey.trim()) {
    hdrs['X-Admin-Api-Key'] = config.adminKey.trim();
  }
  if (opts?.body !== undefined && !hdrs['Content-Type']) {
    hdrs['Content-Type'] = 'application/json';
  }
  const url = `${base}${path}`;
  const curl = buildCurl(method, url, hdrs, opts?.body);
  const t0 = performance.now();

  try {
    const resp = await fetch(url, { method, headers: hdrs, body: opts?.body, signal: opts?.signal });
    const ms = Number((performance.now() - t0).toFixed(1));
    const text = await resp.text();
    let data: unknown = text;
    try {
      data = text ? JSON.parse(text) : {};
    } catch {
      // keep raw text
    }
    return {
      id: `${Date.now()}-${Math.random().toString(16).slice(2, 6)}`,
      timestamp: new Date().toLocaleTimeString(),
      method,
      path,
      status: resp.status,
      ms,
      etag: resp.headers.get('ETag') || '—',
      correlationId: resp.headers.get('X-Correlation-Id') || '—',
      data,
      title,
      curl,
    };
  } catch (err) {
    return {
      id: `${Date.now()}-${Math.random().toString(16).slice(2, 6)}`,
      timestamp: new Date().toLocaleTimeString(),
      method,
      path,
      status: 0,
      ms: Number((performance.now() - t0).toFixed(1)),
      etag: '—',
      correlationId: '—',
      data: { error: String(err), hint: 'Check API Base URL, server status, and CORS settings.' },
      title,
      curl,
    };
  }
}
