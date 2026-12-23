import { useState } from 'react';
import { Activity, Copy, Download, GitCompare, Loader2, Webhook } from 'lucide-react';
import type { RunApiFn } from '../App';
import type { ApiResult } from '../lib/api';
import { hmacSha256Hex } from '../utils/export';

interface ViewProps {
  runApi: RunApiFn;
}

export function DiffView({ runApi }: ViewProps) {
  const [dataset, setDataset] = useState('TARGET2-EUR');
  const [fromVer, setFromVer] = useState('2026-v1');
  const [toVer, setToVer] = useState('2026-v2');
  const [busy, setBusy] = useState(false);

  const runDiff = async () => {
    setBusy(true);
    try {
      const q = new URLSearchParams({ fromVersion: fromVer.trim(), toVersion: toVer.trim() });
      await runApi(
        `Diff: ${dataset} (${fromVer} → ${toVer})`,
        'GET',
        `/api/v1/calendars/${encodeURIComponent(dataset.trim())}/diff?${q.toString()}`,
      );
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className="panel fade-in">
      <div className="panel-head">
        <div>
          <h2>Calendar Version Diff</h2>
          <span className="meta">Compare added, removed, and modified holidays between two immutable revisions.</span>
        </div>
      </div>
      <div className="form-grid">
        <div className="field">
          <label htmlFor="diffDataset">Dataset Key</label>
          <input id="diffDataset" value={dataset} onChange={(e) => setDataset(e.target.value)} />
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
        <button id="diffBtn" className="btn primary" disabled={busy} onClick={runDiff}>
          {busy ? <Loader2 size={15} className="spin" /> : <GitCompare size={15} />}
          {busy ? 'Comparing…' : 'Compare Versions'}
        </button>
      </div>
    </section>
  );
}

export function AdminSyncView({ runApi }: ViewProps) {
  const [country, setCountry] = useState('DE');
  const [startYear, setStartYear] = useState('2026');
  const [yearsAhead, setYearsAhead] = useState('5');
  const [busyKey, setBusyKey] = useState<string | null>(null);

  const run = async (key: string, title: string, method: string, path: string) => {
    setBusyKey(key);
    try {
      await runApi(title, method, path, { admin: true });
    } finally {
      setBusyKey(null);
    }
  };

  const disabled = busyKey !== null;

  return (
    <section className="panel fade-in">
      <div className="panel-head">
        <div>
          <h2>Global Country Sync (204 Countries)</h2>
          <span className="meta">Protected by constant-time X-Admin-Api-Key (configure in the Settings bar).</span>
        </div>
      </div>
      <div className="form-grid">
        <div className="field">
          <label htmlFor="syncCountry">ISO-2 Country Code</label>
          <input id="syncCountry" maxLength={2} value={country} onChange={(e) => setCountry(e.target.value.toUpperCase())} />
        </div>
        <div className="field">
          <label htmlFor="syncStartYear">Start Year</label>
          <input id="syncStartYear" type="number" min={2000} max={2099} value={startYear} onChange={(e) => setStartYear(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="syncYearsAhead">Rolling Horizon: <strong>{yearsAhead} yr</strong></label>
          <input id="syncYearsAhead" type="range" min={1} max={10} value={yearsAhead} onChange={(e) => setYearsAhead(e.target.value)} />
        </div>
      </div>
      <div className="actions">
        <button
          id="syncOneRangeBtn"
          className="btn primary"
          disabled={disabled}
          onClick={() => run('one', `Sync ${country} (${yearsAhead}y)`, 'POST', `/api/v1/admin/sync/countries/${encodeURIComponent(country.trim())}/range?startYear=${startYear}&yearsAhead=${yearsAhead}`)}
        >
          {busyKey === 'one' ? <Loader2 size={15} className="spin" /> : <Download size={15} />}
          {busyKey === 'one' ? 'Syncing…' : `Sync ${country} Range`}
        </button>
        <button
          id="syncAllYearBtn"
          className="btn ghost"
          disabled={disabled}
          onClick={() => run('allYear', `All Countries (${startYear})`, 'POST', `/api/v1/admin/sync/all-countries?year=${startYear}`)}
        >
          {busyKey === 'allYear' ? <Loader2 size={15} className="spin" /> : null}
          Sync All 204 (1 Year)
        </button>
        <button
          id="syncAllRangeBtn"
          className="btn ghost"
          disabled={disabled}
          onClick={() => run('allRange', `All Countries (${yearsAhead}y)`, 'POST', `/api/v1/admin/sync/all-countries/range?startYear=${startYear}&yearsAhead=${yearsAhead}`)}
        >
          {busyKey === 'allRange' ? <Loader2 size={15} className="spin" /> : null}
          Sync All 204 (Range)
        </button>
        <button
          id="statsBtn"
          className="btn ghost"
          disabled={disabled}
          onClick={() => run('stats', 'Admin Sync Stats', 'GET', '/api/v1/admin/sync/stats')}
        >
          {busyKey === 'stats' ? <Loader2 size={15} className="spin" /> : <Activity size={15} />}
          View Stats
        </button>
      </div>
    </section>
  );
}

export function WebhookView({ runApi, onResult }: ViewProps & { onResult: (res: ApiResult) => void }) {
  const [dataset, setDataset] = useState('TARGET2-EUR');
  const [secret, setSecret] = useState('');
  const [payload, setPayload] = useState('{"dataset":"TARGET2-EUR","version":"2026-v2"}');
  const [previewSig, setPreviewSig] = useState('');
  const [copyMsg, setCopyMsg] = useState('');
  const [busy, setBusy] = useState(false);

  let jsonValid = true;
  try {
    JSON.parse(payload);
  } catch {
    jsonValid = false;
  }

  const send = async () => {
    setBusy(true);
    try {
      const sig = await hmacSha256Hex(secret, payload);
      setPreviewSig(sig);
      await runApi(
        `Webhook: ${dataset}`,
        'POST',
        `/api/v1/webhooks/calendars/${encodeURIComponent(dataset.trim())}`,
        { body: payload, extraHeaders: { 'X-CalenSync-Signature': sig } },
      );
    } catch (err) {
      onResult({
        id: `${Date.now()}-${Math.random().toString(16).slice(2, 6)}`,
        timestamp: new Date().toLocaleTimeString(),
        method: 'POST',
        path: `/api/v1/webhooks/calendars/${encodeURIComponent(dataset.trim())}`,
        status: 0,
        ms: 0,
        etag: '—',
        correlationId: '—',
        data: { error: err instanceof Error ? err.message : String(err) },
        title: `Webhook: ${dataset}`,
        curl: '',
      });
    } finally {
      setBusy(false);
    }
  };

  const copySig = async () => {
    try {
      await navigator.clipboard.writeText(previewSig);
      setCopyMsg('Copied!');
    } catch {
      setCopyMsg('Copy failed');
    }
    setTimeout(() => setCopyMsg(''), 1800);
  };

  return (
    <section className="panel fade-in">
      <div className="panel-head">
        <div>
          <h2>Webhook HMAC-SHA256 Studio</h2>
          <span className="meta">Signs payloads locally in-browser via Web Crypto API before sending.</span>
        </div>
        <span className={`pill ${jsonValid ? 'ok' : 'err'}`}>{jsonValid ? 'Valid JSON' : 'Invalid JSON'}</span>
      </div>
      <div className="form-grid">
        <div className="field">
          <label htmlFor="whDataset">Dataset Key</label>
          <input id="whDataset" value={dataset} onChange={(e) => setDataset(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="whSecret">Webhook Secret</label>
          <input id="whSecret" type="password" placeholder="Enter CALENSYNC_WEBHOOK_SECRET" value={secret} onChange={(e) => setSecret(e.target.value)} />
        </div>
      </div>
      <div className="field" style={{ marginTop: 12 }}>
        <label htmlFor="whPayload">Raw JSON Payload</label>
        <textarea id="whPayload" rows={4} value={payload} onChange={(e) => setPayload(e.target.value)} />
      </div>
      <div className="actions">
        <button id="sendWebhookBtn" className="btn primary" disabled={busy} onClick={send}>
          {busy ? <Loader2 size={15} className="spin" /> : <Webhook size={15} />}
          {busy ? 'Signing & Sending…' : 'Sign & Send Webhook'}
        </button>
        {previewSig && (
          <button className="btn ghost sm mono" onClick={copySig}>
            <Copy size={13} /> {copyMsg || `${previewSig.slice(0, 26)}…`}
          </button>
        )}
      </div>
    </section>
  );
}
