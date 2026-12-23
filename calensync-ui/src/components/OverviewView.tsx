import { Activity, ArrowRight, CalendarDays, Globe2, ShieldCheck, Zap } from 'lucide-react';
import type { ApiConfig } from '../lib/api';
import type { ViewId } from './Sidebar';

interface OverviewViewProps {
  config: ApiConfig;
  health: 'checking' | 'up' | 'down';
  onNavigate: (view: ViewId) => void;
  onQuickLookup: (dataset: string, date: string) => void;
}

export default function OverviewView({ config, health, onNavigate, onQuickLookup }: OverviewViewProps) {
  const base = config.baseUrl.trim().replace(/\/+$/, '');
  return (
    <div className="view-stack">
      <section className="hero-strip">
        <div>
          <h2>Clearing Calendar &amp; Reference-Data Studio</h2>
          <p>
            Deterministic cross-border value dates, <strong>204-country</strong> holiday coverage, L1/L2 versioned
            caching, and Spring AI MCP tools — with zero-LLM math on the hot path.
          </p>
        </div>
        <button className="btn primary" onClick={() => onNavigate('calendar')}>
          Open Live Calendar <ArrowRight size={15} />
        </button>
      </section>

      <div className="kpi-grid">
        <div className="kpi-card">
          <div className="kpi-label"><Activity size={14} /> Engine Status</div>
          <div className={`kpi-value ${health === 'up' ? 'text-ok' : health === 'down' ? 'text-err' : 'muted'}`}>
            {health === 'up' ? 'Healthy' : health === 'down' ? 'Offline' : 'Checking'}
          </div>
          <div className="kpi-sub mono">{base}</div>
        </div>
        <div className="kpi-card">
          <div className="kpi-label"><Globe2 size={14} /> Global Coverage</div>
          <div className="kpi-value">204</div>
          <div className="kpi-sub">Countries · 5-year rolling horizon</div>
        </div>
        <div className="kpi-card">
          <div className="kpi-label"><Zap size={14} /> Warm L1 Target</div>
          <div className="kpi-value">&lt; 10 ms</div>
          <div className="kpi-sub">Versioned Caffeine + Redis keys</div>
        </div>
        <div className="kpi-card">
          <div className="kpi-label"><ShieldCheck size={14} /> Security Controls</div>
          <div className="kpi-value">Active</div>
          <div className="kpi-sub">OWASP · HMAC · Rate Limit</div>
        </div>
      </div>

      <section className="panel">
        <div className="panel-head">
          <h3>Quick Checks</h3>
          <span className="meta">One-click live lookups against your running backend</span>
        </div>
        <div className="quick-grid">
          <button className="quick-tile" onClick={() => onQuickLookup('TARGET2-EUR', '2026-12-25')}>
            <CalendarDays size={16} />
            <div>
              <strong>TARGET2 Christmas</strong>
              <span>TARGET2-EUR · 2026-12-25</span>
            </div>
          </button>
          <button className="quick-tile" onClick={() => onQuickLookup('CC-US', '2029-11-22')}>
            <CalendarDays size={16} />
            <div>
              <strong>US Thanksgiving 2029</strong>
              <span>CC-US · 5-year live data</span>
            </div>
          </button>
          <button className="quick-tile" onClick={() => onQuickLookup('CC-DE', '2030-01-01')}>
            <CalendarDays size={16} />
            <div>
              <strong>Germany New Year 2030</strong>
              <span>CC-DE · 5-year live data</span>
            </div>
          </button>
          <button className="quick-tile" onClick={() => onQuickLookup('RBI-INR', '2026-08-15')}>
            <CalendarDays size={16} />
            <div>
              <strong>India Independence Day</strong>
              <span>RBI-INR · 2026-08-15</span>
            </div>
          </button>
        </div>
      </section>
    </div>
  );
}
