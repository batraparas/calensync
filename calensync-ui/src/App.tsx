import { useCallback, useEffect, useRef, useState } from 'react';
import { RefreshCw, X } from 'lucide-react';
import Sidebar, { NAV_ITEMS, type ViewId } from './components/Sidebar';
import OverviewView from './components/OverviewView';
import CalendarGridView from './components/CalendarGridView';
import CorridorView from './components/CorridorView';
import { AdminSyncView, DiffView, WebhookView } from './components/OtherViews';
import ResultDrawer from './components/ResultDrawer';
import { callCalenSync, getBaseUrl, type ApiConfig, type ApiResult } from './lib/api';

const VIEW_ORDER: ViewId[] = NAV_ITEMS.map((item) => item.id);

export type RunApiFn = (
  title: string,
  method: string,
  path: string,
  opts?: { admin?: boolean; body?: string; extraHeaders?: Record<string, string> },
) => Promise<ApiResult>;

function getInitialTheme(): 'light' | 'dark' {
  try {
    const saved = localStorage.getItem('calensync-theme');
    if (saved === 'dark' || saved === 'light') return saved;
  } catch {
    // ignore storage errors
  }
  return 'light';
}

export default function App() {
  const [view, setView] = useState<ViewId>('calendar');
  const [theme, setTheme] = useState<'light' | 'dark'>(getInitialTheme);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [config, setConfig] = useState<ApiConfig>({
    baseUrl: 'http://localhost:8080',
    tenantId: 'default',
    adminKey: '',
  });
  const [health, setHealth] = useState<'checking' | 'up' | 'down'>('checking');
  const [loading, setLoading] = useState(false);
  const [result, setResult] = useState<ApiResult | null>(null);
  const [history, setHistory] = useState<ApiResult[]>([]);
  const healthAbortRef = useRef<AbortController | null>(null);

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
    try {
      localStorage.setItem('calensync-theme', theme);
    } catch {
      // ignore storage errors
    }
  }, [theme]);

  const checkHealth = useCallback(async () => {
    healthAbortRef.current?.abort();
    const controller = new AbortController();
    healthAbortRef.current = controller;

    setHealth('checking');
    const base = getBaseUrl(config);
    try {
      const r = await fetch(`${base}/actuator/health`, { signal: controller.signal });
      const json = await r.json();
      if (!controller.signal.aborted) {
        setHealth(json.status === 'UP' ? 'up' : 'down');
      }
    } catch (err) {
      if ((err as Error)?.name !== 'AbortError' && !controller.signal.aborted) {
        setHealth('down');
      }
    }
  }, [config.baseUrl]);

  useEffect(() => {
    checkHealth();
    return () => healthAbortRef.current?.abort();
  }, [checkHealth]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.metaKey || e.ctrlKey || e.altKey) return;
      const target = e.target as HTMLElement | null;
      const tag = target?.tagName;
      if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || target?.isContentEditable) return;
      const idx = Number(e.key) - 1;
      if (idx >= 0 && idx < VIEW_ORDER.length) {
        setView(VIEW_ORDER[idx]);
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, []);

  const pushResult = useCallback((res: ApiResult) => {
    setResult(res);
    setHistory((prev) => [res, ...prev.filter((p) => p.id !== res.id)].slice(0, 5));
  }, []);

  const runApi: RunApiFn = useCallback(
    async (title, method, path, opts) => {
      setLoading(true);
      try {
        const res = await callCalenSync(config, title, method, path, opts);
        pushResult(res);
        return res;
      } finally {
        setLoading(false);
      }
    },
    [config, pushResult],
  );

  const handleQuickLookup = (dataset: string, date: string) =>
    runApi(
      `Day: ${dataset} (${date})`,
      'GET',
      `/api/v1/calendars/${encodeURIComponent(dataset)}/days/${date}`,
    );

  return (
    <div className="app-shell">
      <Sidebar
        active={view}
        onSelect={setView}
        health={health}
        tenantId={config.tenantId}
        theme={theme}
        onToggleTheme={() => setTheme((t) => (t === 'light' ? 'dark' : 'light'))}
        onOpenSettings={() => setSettingsOpen((o) => !o)}
      />

      <main className="workspace">
        {settingsOpen && (
          <section className="panel settings-drawer fade-in">
            <div className="panel-head">
              <h3>Connection &amp; Credentials</h3>
              <button className="btn ghost sm" onClick={() => setSettingsOpen(false)} aria-label="Close settings">
                <X size={14} />
              </button>
            </div>
            <div className="form-grid">
              <div className="field">
                <label htmlFor="apiBase">API Base URL</label>
                <input
                  id="apiBase"
                  value={config.baseUrl}
                  onChange={(e) => setConfig((c) => ({ ...c, baseUrl: e.target.value }))}
                />
              </div>
              <div className="field">
                <label htmlFor="tenantId">Tenant ID (X-Tenant-Id)</label>
                <input
                  id="tenantId"
                  value={config.tenantId}
                  onChange={(e) => setConfig((c) => ({ ...c, tenantId: e.target.value }))}
                />
              </div>
              <div className="field">
                <label htmlFor="adminKey">Admin Key (X-Admin-Api-Key)</label>
                <input
                  id="adminKey"
                  type="password"
                  placeholder="Required for Global Sync"
                  value={config.adminKey}
                  onChange={(e) => setConfig((c) => ({ ...c, adminKey: e.target.value }))}
                />
              </div>
            </div>
            <div className="actions">
              <button id="checkHealthBtn" className="btn primary sm" onClick={checkHealth}>
                <RefreshCw size={14} className={health === 'checking' ? 'spin' : ''} /> Test Connection
              </button>
            </div>
          </section>
        )}

        {view === 'overview' && (
          <OverviewView
            config={config}
            health={health}
            onNavigate={setView}
            onQuickLookup={handleQuickLookup}
          />
        )}
        {view === 'calendar' && <CalendarGridView config={config} runApi={runApi} />}
        {view === 'corridor' && <CorridorView runApi={runApi} />}
        {view === 'diff' && <DiffView runApi={runApi} />}
        {view === 'sync' && <AdminSyncView runApi={runApi} />}
        {view === 'webhook' && <WebhookView runApi={runApi} onResult={pushResult} />}

        <ResultDrawer
          result={result}
          history={history}
          loading={loading}
          onSelectHistory={(item) => setResult(item)}
        />
      </main>
    </div>
  );
}
