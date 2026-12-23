import { useCallback, useEffect, useState } from 'react';
import {
  Activity,
  ArrowLeftRight,
  CalendarDays,
  Clock,
  Copy,
  Download,
  FileJson,
  FileSpreadsheet,
  FileText,
  GitCompare,
  LayoutDashboard,
  RefreshCw,
  ShieldCheck,
  Terminal,
  Webhook,
} from 'lucide-react';
import {
  buildCurl,
  exportCsv,
  exportJson,
  exportPdf,
  exportXlsx,
  hmacSha256Hex,
  toMarkdown,
} from './utils/export';

type TabId = 'overview' | 'day' | 'corridor' | 'diff' | 'sync' | 'webhook';

interface ApiResult {
  status: number;
  ms: number;
  etag: string;
  correlationId: string;
  data: unknown;
  title: string;
  curl: string;
}

const PRESET_DATASETS = [
  'TARGET2-EUR',
  'RBI-INR',
  'CC-US',
  'CC-DE',
  'CC-GB',
  'CC-IN',
  'CC-JP',
  'CC-FR',
  'CC-CA',
  'CC-AU',
  'CC-SG',
];

export default function App() {
  const [tab, setTab] = useState<TabId>('day');
  const [apiBase, setApiBase] = useState('http://localhost:8080');
  const [tenantId, setTenantId] = useState('default');
  const [adminKey, setAdminKey] = useState('');
  const [health, setHealth] = useState<'checking' | 'up' | 'down'>('checking');
  const [loading, setLoading] = useState(false);
  const [result, setResult] = useState<ApiResult | null>(null);
  const [notice, setNotice] = useState('');

  // Day & cut-off state
  const [dayDataset, setDayDataset] = useState('TARGET2-EUR');
  const [dayDate, setDayDate] = useState('2026-12-25');

  // Corridor state
  const [srcCal, setSrcCal] = useState('TARGET2-EUR');
  const [dstCal, setDstCal] = useState('RBI-INR');
  const [settlementDays, setSettlementDays] = useState('1');
  const [zoneId, setZoneId] = useState('Europe/Berlin');
  const [cutOffTime, setCutOffTime] = useState('15:00');
  const [submittedAt, setSubmittedAt] = useState('2026-12-24T12:00:00Z');

  // Diff state
  const [diffDataset, setDiffDataset] = useState('TARGET2-EUR');
  const [fromVer, setFromVer] = useState('2026-v1');
  const [toVer, setToVer] = useState('2026-v2');

  // Admin sync state
  const [syncCountry, setSyncCountry] = useState('DE');
  const [syncStartYear, setSyncStartYear] = useState('2026');
  const [syncYearsAhead, setSyncYearsAhead] = useState('5');

  // Webhook state
  const [whDataset, setWhDataset] = useState('TARGET2-EUR');
  const [whSecret, setWhSecret] = useState('');
  const [whPayload, setWhPayload] = useState('{"dataset":"TARGET2-EUR","version":"2026-v2"}');

  const base = apiBase.trim().replace(/\/+$/, '');

  const flash = (msg: string) => {
    setNotice(msg);
    setTimeout(() => setNotice(''), 2500);
  };

  const checkHealth = useCallback(async () => {
    setHealth('checking');
    try {
      const r = await fetch(`${base}/actuator/health`);
      const json = await r.json();
      setHealth(json.status === 'UP' ? 'up' : 'down');
    } catch {
      setHealth('down');
    }
  }, [base]);

  useEffect(() => {
    checkHealth();
  }, [checkHealth]);

  const callApi = async (
    title: string,
    method: string,
    path: string,
    opts?: { admin?: boolean; body?: string; extraHeaders?: Record<string, string> },
  ) => {
    const hdrs: Record<string, string> = {
      'X-Tenant-Id': tenantId.trim() || 'default',
      ...(opts?.extraHeaders || {}),
    };
    if (opts?.admin && adminKey.trim()) {
      hdrs['X-Admin-Api-Key'] = adminKey.trim();
    }
    if (opts?.body !== undefined && !hdrs['Content-Type']) {
      hdrs['Content-Type'] = 'application/json';
    }
    const url = `${base}${path}`;
    const curl = buildCurl(method, url, hdrs, opts?.body);
    setLoading(true);
    const t0 = performance.now();
    try {
      const resp = await fetch(url, { method, headers: hdrs, body: opts?.body });
      const ms = Number((performance.now() - t0).toFixed(1));
      const text = await resp.text();
      let parsed: unknown = text;
      try {
        parsed = text ? JSON.parse(text) : {};
      } catch {
        // leave plain text
      }
      setResult({
        status: resp.status,
        ms,
        etag: resp.headers.get('ETag') || '—',
        correlationId: resp.headers.get('X-Correlation-Id') || '—',
        data: parsed,
        title,
        curl,
      });
    } catch (err) {
      setResult({
        status: 0,
        ms: Number((performance.now() - t0).toFixed(1)),
        etag: '—',
        correlationId: '—',
        data: { error: String(err), hint: 'Verify API Base URL and CORS allowed origins.' },
        title,
        curl,
      });
    } finally {
      setLoading(false);
    }
  };

  const renderStatusBadge = () => {
    if (!result) return null;
    const cls = result.status >= 200 && result.status < 300 ? 'ok' : result.status === 429 ? 'warn' : 'err';
    return <span className={`badge ${cls}`}>HTTP {result.status || 'ERR'}</span>;
  };

  return (
    <>
      <header className="topbar">
        <div className="brand">
          <div className="logo">CS</div>
          <div>
            <h1>CalenSync Studio</h1>
            <p className="subtitle">Optional React + Vite Developer Console · .xlsx &amp; .pdf Exports</p>
          </div>
        </div>
        <div className="top-actions">
          <span className={`status-pill ${health}`} id="healthStatus">
            <span className="dot" />
            <span>{health === 'up' ? 'API UP' : health === 'down' ? 'API Offline' : 'Checking…'}</span>
          </span>
        </div>
      </header>

      <main className="shell">
        <section className="card connection-bar">
          <div className="field">
            <label htmlFor="apiBase">API Base URL</label>
            <input id="apiBase" value={apiBase} onChange={(e) => setApiBase(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="tenantId">Tenant ID (X-Tenant-Id)</label>
            <input id="tenantId" value={tenantId} onChange={(e) => setTenantId(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="adminKey">Admin Key (optional, for Sync)</label>
            <input
              id="adminKey"
              type="password"
              placeholder="X-Admin-Api-Key"
              value={adminKey}
              onChange={(e) => setAdminKey(e.target.value)}
            />
          </div>
          <button id="checkHealthBtn" className="btn" onClick={checkHealth}>
            <RefreshCw size={15} /> Test Connection
          </button>
        </section>

        <datalist id="datasetPresets">
          {PRESET_DATASETS.map((d) => (
            <option key={d} value={d} />
          ))}
        </datalist>

        <nav className="tabs" role="tablist">
          <button className={`tab ${tab === 'overview' ? 'active' : ''}`} data-tab="overview" onClick={() => setTab('overview')}>
            <LayoutDashboard size={15} /> Overview
          </button>
          <button className={`tab ${tab === 'day' ? 'active' : ''}`} data-tab="day" onClick={() => setTab('day')}>
            <CalendarDays size={15} /> Day Lookup
          </button>
          <button className={`tab ${tab === 'corridor' ? 'active' : ''}`} data-tab="corridor" onClick={() => setTab('corridor')}>
            <ArrowLeftRight size={15} /> Value-Date Calculator
          </button>
          <button className={`tab ${tab === 'diff' ? 'active' : ''}`} data-tab="diff" onClick={() => setTab('diff')}>
            <GitCompare size={15} /> Version Diff
          </button>
          <button className={`tab ${tab === 'sync' ? 'active' : ''}`} data-tab="sync" onClick={() => setTab('sync')}>
            <ShieldCheck size={15} /> Admin Sync (204 Countries)
          </button>
          <button className={`tab ${tab === 'webhook' ? 'active' : ''}`} data-tab="webhook" onClick={() => setTab('webhook')}>
            <Webhook size={15} /> Webhook HMAC Tester
          </button>
        </nav>

        {tab === 'overview' && (
          <section className="card panel">
            <h2>CalenSync Platform Overview</h2>
            <p className="hint">Optional standalone frontend communicating purely over REST + CORS with the Java 21 backend.</p>
            <div className="quick-links">
              <a className="link-card" href={`${base}/actuator/health`} target="_blank" rel="noopener noreferrer">
                <strong><Activity size={14} /> Actuator Health</strong>
                <span>{base}/actuator/health</span>
              </a>
              <a className="link-card" href={`${base}/actuator/prometheus`} target="_blank" rel="noopener noreferrer">
                <strong><Activity size={14} /> Prometheus Metrics</strong>
                <span>{base}/actuator/prometheus</span>
              </a>
              <a className="link-card" href="http://localhost:3001/d/calensync-overview/calensync-overview" target="_blank" rel="noopener noreferrer">
                <strong><LayoutDashboard size={14} /> Grafana Dashboard</strong>
                <span>http://localhost:3001 (admin / admin)</span>
              </a>
              <a className="link-card" href="http://localhost:9090/targets" target="_blank" rel="noopener noreferrer">
                <strong><Activity size={14} /> Prometheus Targets</strong>
                <span>http://localhost:9090/targets</span>
              </a>
            </div>
          </section>
        )}

        {tab === 'day' && (
          <section className="card panel">
            <h2>Day &amp; Live Cut-Off Lookup</h2>
            <p className="hint">Query any clearing calendar (TARGET2-EUR, RBI-INR) or country (CC-US, CC-DE, CC-GB, …).</p>
            <div className="grid">
              <div className="field">
                <label htmlFor="dayDataset">Calendar / Country Dataset</label>
                <input id="dayDataset" list="datasetPresets" value={dayDataset} onChange={(e) => setDayDataset(e.target.value)} />
              </div>
              <div className="field">
                <label htmlFor="dayDate">Date</label>
                <input id="dayDate" type="date" value={dayDate} onChange={(e) => setDayDate(e.target.value)} />
              </div>
            </div>
            <div className="actions">
              <button
                id="lookupDayBtn"
                className="btn primary"
                disabled={loading}
                onClick={() => callApi(`Day Lookup: ${dayDataset} (${dayDate})`, 'GET', `/api/v1/calendars/${encodeURIComponent(dayDataset.trim())}/days/${dayDate}`)}
              >
                <CalendarDays size={15} /> Lookup Day
              </button>
              <button
                id="lookupCutoffBtn"
                className="btn"
                disabled={loading}
                onClick={() => callApi(`Cut-Off Check: ${dayDataset}`, 'GET', `/api/v1/calendars/${encodeURIComponent(dayDataset.trim())}/cut-off`)}
              >
                <Clock size={15} /> Check Live Cut-Off
              </button>
            </div>
          </section>
        )}

        {tab === 'corridor' && (
          <section className="card panel">
            <h2>Cross-Border Corridor Value-Date Calculator</h2>
            <p className="hint">Pure deterministic Java math comparing cross-timezone cut-offs, half-days, holidays, and T+N lag.</p>
            <div className="grid">
              <div className="field">
                <label htmlFor="srcCal">Source Calendar</label>
                <input id="srcCal" list="datasetPresets" value={srcCal} onChange={(e) => setSrcCal(e.target.value)} />
              </div>
              <div className="field">
                <label htmlFor="dstCal">Target Calendar</label>
                <input id="dstCal" list="datasetPresets" value={dstCal} onChange={(e) => setDstCal(e.target.value)} />
              </div>
              <div className="field">
                <label htmlFor="settlementDays">Settlement Days (T+N)</label>
                <input id="settlementDays" type="number" min={0} max={30} value={settlementDays} onChange={(e) => setSettlementDays(e.target.value)} />
              </div>
              <div className="field">
                <label htmlFor="zoneId">Corridor ZoneId</label>
                <input id="zoneId" value={zoneId} onChange={(e) => setZoneId(e.target.value)} />
              </div>
              <div className="field">
                <label htmlFor="cutOffTime">Cut-Off Time</label>
                <input id="cutOffTime" value={cutOffTime} onChange={(e) => setCutOffTime(e.target.value)} />
              </div>
              <div className="field">
                <label htmlFor="submittedAt">Submitted At (ISO-8601 UTC)</label>
                <input id="submittedAt" value={submittedAt} onChange={(e) => setSubmittedAt(e.target.value)} />
              </div>
            </div>
            <div className="actions">
              <button
                id="calcValueDateBtn"
                className="btn primary"
                disabled={loading}
                onClick={() => {
                  const q = new URLSearchParams({
                    source: srcCal.trim(),
                    target: dstCal.trim(),
                    settlementDays,
                    zoneId: zoneId.trim(),
                    cutOffTime: cutOffTime.trim(),
                    submittedAt: submittedAt.trim(),
                  });
                  callApi(`Value Date: ${srcCal} → ${dstCal}`, 'GET', `/api/v1/corridors/value-date?${q.toString()}`);
                }}
              >
                <ArrowLeftRight size={15} /> Calculate Value Date
              </button>
            </div>
          </section>
        )}

        {tab === 'diff' && (
          <section className="card panel">
            <h2>Calendar Version Diff</h2>
            <p className="hint">Compare two immutable calendar revisions (added, removed, modified entries).</p>
            <div className="grid">
              <div className="field">
                <label htmlFor="diffDataset">Dataset Key</label>
                <input id="diffDataset" list="datasetPresets" value={diffDataset} onChange={(e) => setDiffDataset(e.target.value)} />
              </div>
              <div className="field">
                <label htmlFor="fromVer">From Version</label>
                <input id="fromVer" value={fromVer} onChange={(e) => setFromVer(e.target.value)} />
              </div>
              <div className="field">
                <label htmlFor="toVer">To Version</label>
                <input id="toVer" value={toVer} onChange={(e) => setToVer(e.target.value)} />
              </div>
            </div>
            <div className="actions">
              <button
                id="diffBtn"
                className="btn primary"
                disabled={loading}
                onClick={() => {
                  const q = new URLSearchParams({ fromVersion: fromVer.trim(), toVersion: toVer.trim() });
                  callApi(`Diff: ${diffDataset} (${fromVer} → ${toVer})`, 'GET', `/api/v1/calendars/${encodeURIComponent(diffDataset.trim())}/diff?${q.toString()}`);
                }}
              >
                <GitCompare size={15} /> Compare Versions
              </button>
            </div>
          </section>
        )}

        {tab === 'sync' && (
          <section className="card panel">
            <h2>Admin Ingestion &amp; Rolling Multi-Year Sync</h2>
            <p className="hint">Requires your X-Admin-Api-Key in the connection bar above.</p>
            <div className="grid">
              <div className="field">
                <label htmlFor="syncCountry">Country Code (ISO-2)</label>
                <input id="syncCountry" maxLength={2} value={syncCountry} onChange={(e) => setSyncCountry(e.target.value.toUpperCase())} />
              </div>
              <div className="field">
                <label htmlFor="syncStartYear">Start Year</label>
                <input id="syncStartYear" type="number" min={2000} max={2099} value={syncStartYear} onChange={(e) => setSyncStartYear(e.target.value)} />
              </div>
              <div className="field">
                <label htmlFor="syncYearsAhead">Years Ahead (Horizon)</label>
                <input id="syncYearsAhead" type="number" min={1} max={20} value={syncYearsAhead} onChange={(e) => setSyncYearsAhead(e.target.value)} />
              </div>
            </div>
            <div className="actions">
              <button
                id="syncOneRangeBtn"
                className="btn primary"
                disabled={loading}
                onClick={() => {
                  const q = new URLSearchParams({ startYear: syncStartYear, yearsAhead: syncYearsAhead });
                  callApi(`Multi-Year Sync: ${syncCountry}`, 'POST', `/api/v1/admin/sync/countries/${encodeURIComponent(syncCountry.trim())}/range?${q.toString()}`, { admin: true });
                }}
              >
                <Download size={15} /> Sync Country (Range)
              </button>
              <button
                id="syncAllYearBtn"
                className="btn"
                disabled={loading}
                onClick={() => callApi(`All Countries Sync: ${syncStartYear}`, 'POST', `/api/v1/admin/sync/all-countries?year=${encodeURIComponent(syncStartYear)}`, { admin: true })}
              >
                Sync All 204 Countries (1 Year)
              </button>
              <button
                id="syncAllRangeBtn"
                className="btn"
                disabled={loading}
                onClick={() => {
                  const q = new URLSearchParams({ startYear: syncStartYear, yearsAhead: syncYearsAhead });
                  callApi('All Countries Multi-Year Sync', 'POST', `/api/v1/admin/sync/all-countries/range?${q.toString()}`, { admin: true });
                }}
              >
                Sync All 204 Countries (Range)
              </button>
              <button
                id="statsBtn"
                className="btn"
                disabled={loading}
                onClick={() => callApi('Admin Sync Stats', 'GET', '/api/v1/admin/sync/stats', { admin: true })}
              >
                <Activity size={15} /> View Sync Stats
              </button>
            </div>
          </section>
        )}

        {tab === 'webhook' && (
          <section className="card panel">
            <h2>Webhook HMAC-SHA256 Tester</h2>
            <p className="hint">Computes sha256=HMAC signature in-browser via Web Crypto API and posts to /api/v1/webhooks.</p>
            <div className="grid">
              <div className="field">
                <label htmlFor="whDataset">Dataset Key</label>
                <input id="whDataset" value={whDataset} onChange={(e) => setWhDataset(e.target.value)} />
              </div>
              <div className="field">
                <label htmlFor="whSecret">Webhook Secret</label>
                <input id="whSecret" type="password" placeholder="Enter CALENSYNC_WEBHOOK_SECRET" value={whSecret} onChange={(e) => setWhSecret(e.target.value)} />
              </div>
            </div>
            <div className="field" style={{ marginTop: 12 }}>
              <label htmlFor="whPayload">Raw JSON Payload</label>
              <textarea id="whPayload" rows={4} value={whPayload} onChange={(e) => setWhPayload(e.target.value)} />
            </div>
            <div className="actions">
              <button
                id="sendWebhookBtn"
                className="btn primary"
                disabled={loading}
                onClick={async () => {
                  try {
                    const sig = await hmacSha256Hex(whSecret, whPayload);
                    await callApi(`Webhook: ${whDataset}`, 'POST', `/api/v1/webhooks/calendars/${encodeURIComponent(whDataset.trim())}`, {
                      body: whPayload,
                      extraHeaders: { 'X-CalenSync-Signature': sig },
                    });
                  } catch (err) {
                    flash(String(err));
                  }
                }}
              >
                <Webhook size={15} /> Sign &amp; Send Webhook
              </button>
            </div>
          </section>
        )}

        <section className="card">
          <div className="result-header">
            <div>
              <h2>
                Response {notice && <span className="notice">{notice}</span>}
              </h2>
              <div className="meta" id="responseMeta">
                {result
                  ? `${result.title} · HTTP ${result.status} · ${result.ms} ms · ETag: ${result.etag} · Correlation-Id: ${result.correlationId}`
                  : 'No request executed yet.'}
              </div>
            </div>
            <div className="export-bar">
              <button id="exportXlsxBtn" className="btn small" disabled={!result} onClick={() => result && exportXlsx(result.data, result.title)}>
                <FileSpreadsheet size={14} /> Export .xlsx
              </button>
              <button
                id="exportPdfBtn"
                className="btn small"
                disabled={!result}
                onClick={() => result && exportPdf(result.data, result.title, `HTTP ${result.status} · ${result.ms} ms`)}
              >
                <FileText size={14} /> Export .pdf
              </button>
              <button id="exportJsonBtn" className="btn small" disabled={!result} onClick={() => result && exportJson(result.data)}>
                <FileJson size={14} /> .json
              </button>
              <button id="exportCsvBtn" className="btn small" disabled={!result} onClick={() => result && exportCsv(result.data)}>
                <FileSpreadsheet size={14} /> .csv
              </button>
              <button
                id="exportMdBtn"
                className="btn small"
                disabled={!result}
                onClick={async () => {
                  if (!result) return;
                  await navigator.clipboard.writeText(toMarkdown(result.data));
                  flash('Markdown copied!');
                }}
              >
                <Copy size={14} /> Markdown
              </button>
              <button
                id="copyCurlBtn"
                className="btn small"
                disabled={!result}
                onClick={async () => {
                  if (!result) return;
                  await navigator.clipboard.writeText(result.curl);
                  flash('cURL copied!');
                }}
              >
                <Terminal size={14} /> cURL
              </button>
            </div>
          </div>

          {result && (
            <div className="kpi-row">
              {renderStatusBadge()}
              <span className="badge">{result.ms} ms</span>
              {result.etag !== '—' && <span className="badge">ETag {result.etag}</span>}
            </div>
          )}

          <pre id="resultOutput" className="output">
            {loading
              ? 'Loading…'
              : result
              ? JSON.stringify(result.data, null, 2)
              : 'Run any query above to inspect structured output and export as .xlsx, .pdf, .json, .csv, Markdown, or cURL.'}
          </pre>
        </section>
      </main>
    </>
  );
}
