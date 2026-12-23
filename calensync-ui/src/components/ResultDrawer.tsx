import { useRef, useState } from 'react';
import {
  Check,
  Copy,
  FileJson,
  FileSpreadsheet,
  FileText,
  History,
  Inbox,
  Table2,
  Terminal,
} from 'lucide-react';
import type { ApiResult } from '../lib/api';
import { exportCsv, exportJson, exportPdf, exportXlsx, toMarkdown, toRows } from '../utils/export';

interface ResultDrawerProps {
  result: ApiResult | null;
  history: ApiResult[];
  loading: boolean;
  onSelectHistory: (item: ApiResult) => void;
}

function statusClass(status: number): string {
  if (status >= 200 && status < 300) return 'ok';
  if (status === 429) return 'warn';
  return 'err';
}

export default function ResultDrawer({ result, history, loading, onSelectHistory }: ResultDrawerProps) {
  const [mode, setMode] = useState<'table' | 'json'>('json');
  const [toast, setToast] = useState('');
  const toastTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  const flash = (msg: string) => {
    if (toastTimerRef.current) clearTimeout(toastTimerRef.current);
    setToast(msg);
    toastTimerRef.current = setTimeout(() => setToast(''), 2200);
  };

  const copyText = async (text: string, okMsg: string) => {
    try {
      await navigator.clipboard.writeText(text);
      flash(okMsg);
    } catch {
      flash('Copy failed');
    }
  };

  const rows = mode === 'table' && result ? toRows(result.data) : [];
  const columns = mode === 'table' ? Array.from(new Set(rows.flatMap((r) => Object.keys(r)))) : [];
  const badgeClass = result ? statusClass(result.status) : '';

  return (
    <section className="panel result-panel">
      <div className="result-top">
        <div className="result-title-group">
          <h3>Inspector</h3>
          {result && !loading && (
            <div className="pill-strip fade-in">
              <span className={`pill ${badgeClass}`}>HTTP {result.status || 'ERR'}</span>
              <span className="pill mono">{result.ms} ms</span>
              {result.etag !== '—' && <span className="pill mono">ETag {result.etag}</span>}
              {toast && (
                <span className="pill ok">
                  <Check size={11} /> {toast}
                </span>
              )}
            </div>
          )}
          <div className="meta" id="responseMeta">
            {loading
              ? 'Loading live response from CalenSync…'
              : result
              ? `${result.title} · ${result.method} ${result.path} · Correlation-Id: ${result.correlationId}`
              : 'Execute any query or click a day on the calendar to inspect payloads and export.'}
          </div>
        </div>

        <div className="result-controls">
          <div className="segmented" role="group" aria-label="View mode">
            <button className={mode === 'json' ? 'active' : ''} onClick={() => setMode('json')}>
              <FileJson size={13} /> JSON
            </button>
            <button className={mode === 'table' ? 'active' : ''} onClick={() => setMode('table')}>
              <Table2 size={13} /> Table
            </button>
          </div>

          <button id="exportXlsxBtn" className="btn ghost sm" disabled={!result || loading} onClick={() => result && exportXlsx(result.data, result.title)}>
            <FileSpreadsheet size={13} /> .xlsx
          </button>
          <button
            id="exportPdfBtn"
            className="btn ghost sm"
            disabled={!result || loading}
            onClick={() => result && exportPdf(result.data, result.title, `HTTP ${result.status} · ${result.ms} ms`)}
          >
            <FileText size={13} /> .pdf
          </button>
          <button id="exportJsonBtn" className="btn ghost sm" disabled={!result || loading} onClick={() => result && exportJson(result.data)}>
            .json
          </button>
          <button id="exportCsvBtn" className="btn ghost sm" disabled={!result || loading} onClick={() => result && exportCsv(result.data)}>
            .csv
          </button>
          <button
            id="exportMdBtn"
            className="btn ghost sm"
            disabled={!result || loading}
            onClick={() => result && copyText(toMarkdown(result.data), 'Markdown copied!')}
          >
            <Copy size={13} /> MD
          </button>
          <button
            id="copyCurlBtn"
            className="btn ghost sm"
            disabled={!result || !result.curl || loading}
            onClick={() => result && copyText(result.curl, 'cURL copied!')}
          >
            <Terminal size={13} /> cURL
          </button>
        </div>
      </div>

      {history.length > 0 && (
        <div className="history-strip">
          <History size={12} />
          {history.map((item) => (
            <button key={item.id} className="history-chip" onClick={() => onSelectHistory(item)}>
              <span className={`dot-inline ${statusClass(item.status)}`} />
              <span>{item.title}</span>
              <span className="mono">{item.ms}ms</span>
            </button>
          ))}
        </div>
      )}

      {loading ? (
        <div className="output skeleton-box" aria-label="Loading response">
          <div className="skeleton-stack">
            <div className="skeleton-bar" style={{ width: '42%' }} />
            <div className="skeleton-bar" style={{ width: '78%' }} />
            <div className="skeleton-bar" style={{ width: '64%' }} />
            <div className="skeleton-bar" style={{ width: '52%' }} />
          </div>
        </div>
      ) : !result ? (
        <div className="empty-state">
          <div className="empty-state-icon"><Inbox size={20} /></div>
          <strong>No response yet</strong>
          <span>Click any date on the calendar, run a corridor calculation, or trigger a quick check to inspect live JSON, table rows, and exports.</span>
        </div>
      ) : mode === 'json' ? (
        <pre id="resultOutput" className="output mono fade-in">
          {JSON.stringify(result.data, null, 2)}
        </pre>
      ) : columns.length === 0 ? (
        <div id="resultOutput" className="empty-state">
          <div className="empty-state-icon"><Table2 size={18} /></div>
          <strong>No columns to display</strong>
          <span>The response returned an empty object. Switch to JSON view to inspect the raw payload.</span>
        </div>
      ) : (
        <div className="table-wrap fade-in" id="resultOutput">
          <table>
            <thead>
              <tr>
                {columns.map((c) => (
                  <th key={c}>{c}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {rows.map((row, idx) => (
                <tr key={idx}>
                  {columns.map((c) => {
                    const v = row[c];
                    const str = v === null || v === undefined ? '—' : typeof v === 'object' ? JSON.stringify(v) : String(v);
                    return <td key={c} className="mono">{str}</td>;
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
