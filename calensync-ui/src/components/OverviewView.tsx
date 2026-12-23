import { Activity, ArrowRight, CalendarDays, Globe2, ShieldCheck, Sparkles, Zap } from 'lucide-react';
import type { ApiConfig } from '../lib/api';
import { getBaseUrl } from '../lib/api';
import type { ViewId } from './Sidebar';

interface OverviewViewProps {
  config: ApiConfig;
  health: 'checking' | 'up' | 'down';
  onNavigate: (view: ViewId) => void;
  onQuickLookup: (dataset: string, date: string) => void;
}

export default function OverviewView({ config, health, onNavigate, onQuickLookup }: OverviewViewProps) {
  const base = getBaseUrl(config);
  return (
    <div className="view-stack fade-in">
      <section className="hero-strip">
        <div>
          <span className="hero-badge"><Sparkles size={12} /> Zero-LLM Fast Path</span>
          <h2>Clearing Calendar &amp; Reference-Data Studio</h2>
          <p>
            Deterministic cross-border value dates, <strong>204-country</strong> holiday coverage, L1/L2 versioned
            caching, and Spring AI MCP tools — built for sub-10ms warm lookups.
          </p>
        </div>
        <button className="btn hero-cta" onClick={() => onNavigate('calendar')}>
          Open Live Calendar <ArrowRight size={15} />
        </button>
      </section>

      <div className="kpi-grid">
        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Engine Status</span>
            <span className="kpi-icon ok"><Activity size={16} /></span>
          </div>
          {health === 'checking' ? (
            <div className="skeleton-bar lg" style={{ width: '58%', marginTop: 8 }} />
          ) : (
            <div className={`kpi-value ${health === 'up' ? 'text-ok' : 'text-err'}`}>
              {health === 'up' ? 'Healthy' : 'Offline'}
            </div>
          )}
          <div className="kpi-sub mono">{base}</div>
        </div>
        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Global Coverage</span>
            <span className="kpi-icon info"><Globe2 size={16} /></span>
          </div>
          <div className="kpi-value">204</div>
          <div className="kpi-sub">Countries · 5-year rolling horizon</div>
        </div>
        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Warm L1 Target</span>
            <span className="kpi-icon warn"><Zap size={16} /></span>
          </div>
          <div className="kpi-value">&lt; 10 ms</div>
          <div className="kpi-sub">Versioned Caffeine + Redis keys</div>
        </div>
        <div className="kpi-card">
          <div className="kpi-top">
            <span className="kpi-label">Security Controls</span>
            <span className="kpi-icon violet"><ShieldCheck size={16} /></span>
          </div>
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
            <span className="quick-tile-icon"><CalendarDays size={16} /></span>
            <div>
              <strong>TARGET2 Christmas</strong>
              <span>TARGET2-EUR · 2026-12-25</span>
            </div>
          </button>
          <button className="quick-tile" onClick={() => onQuickLookup('CC-US', '2029-11-22')}>
            <span className="quick-tile-icon emerald"><CalendarDays size={16} /></span>
            <div>
              <strong>US Thanksgiving 2029</strong>
              <span>CC-US · 5-year live data</span>
            </div>
          </button>
          <button className="quick-tile" onClick={() => onQuickLookup('CC-DE', '2030-01-01')}>
            <span className="quick-tile-icon amber"><CalendarDays size={16} /></span>
            <div>
              <strong>Germany New Year 2030</strong>
              <span>CC-DE · 5-year live data</span>
            </div>
          </button>
          <button className="quick-tile" onClick={() => onQuickLookup('RBI-INR', '2026-08-15')}>
            <span className="quick-tile-icon violet"><CalendarDays size={16} /></span>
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
