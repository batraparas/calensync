import {
  Activity,
  ArrowLeftRight,
  CalendarDays,
  GitCompare,
  LayoutDashboard,
  Moon,
  Settings2,
  ShieldCheck,
  Sun,
  Webhook,
} from 'lucide-react';

export type ViewId = 'overview' | 'calendar' | 'corridor' | 'diff' | 'sync' | 'webhook';

interface SidebarProps {
  active: ViewId;
  onSelect: (view: ViewId) => void;
  health: 'checking' | 'up' | 'down';
  tenantId: string;
  theme: 'light' | 'dark';
  onToggleTheme: () => void;
  onOpenSettings: () => void;
}

export const NAV_ITEMS: { id: ViewId; label: string; key: string; icon: typeof LayoutDashboard }[] = [
  { id: 'overview', label: 'Overview', key: '1', icon: LayoutDashboard },
  { id: 'calendar', label: 'Clearing Calendar', key: '2', icon: CalendarDays },
  { id: 'corridor', label: 'Value-Date Engine', key: '3', icon: ArrowLeftRight },
  { id: 'diff', label: 'Version Diff', key: '4', icon: GitCompare },
  { id: 'sync', label: 'Global Sync', key: '5', icon: ShieldCheck },
  { id: 'webhook', label: 'Webhook Studio', key: '6', icon: Webhook },
];

export default function Sidebar({
  active,
  onSelect,
  health,
  tenantId,
  theme,
  onToggleTheme,
  onOpenSettings,
}: SidebarProps) {
  return (
    <aside className="sidebar">
      <div className="sidebar-brand">
        <div className="brand-mark">CS</div>
        <div>
          <div className="brand-name">CalenSync</div>
          <div className="brand-tag">Treasury Console</div>
        </div>
      </div>

      <div className="sidebar-group-label">WORKSPACE</div>
      <nav className="sidebar-nav" role="tablist" aria-label="CalenSync views">
        {NAV_ITEMS.map(({ id, label, key, icon: Icon }) => (
          <button
            key={id}
            role="tab"
            aria-selected={active === id}
            data-tab={id}
            className={`nav-item ${active === id ? 'active' : ''}`}
            onClick={() => onSelect(id)}
          >
            <span className="nav-icon">
              <Icon size={15} />
            </span>
            <span>{label}</span>
            <kbd>{key}</kbd>
          </button>
        ))}
      </nav>

      <div className="sidebar-group-label">OBSERVABILITY</div>
      <div className="sidebar-links">
        <a href="http://localhost:3001/d/calensync-overview/calensync-overview" target="_blank" rel="noopener noreferrer">
          <Activity size={14} /> Grafana Dashboard
        </a>
        <a href="http://localhost:9090/targets" target="_blank" rel="noopener noreferrer">
          <Activity size={14} /> Prometheus Targets
        </a>
      </div>

      <div className="sidebar-footer">
        <button className="theme-btn" id="themeToggleBtn" onClick={onToggleTheme}>
          {theme === 'light' ? <Moon size={13} /> : <Sun size={13} />}
          <span>{theme === 'light' ? 'Switch to Dark' : 'Switch to Light'}</span>
        </button>
        <div className="footer-row">
          <div className={`health-indicator ${health}`} id="healthStatus">
            <span className="status-dot" />
            <span>{health === 'up' ? 'API UP' : health === 'down' ? 'API Offline' : 'Checking…'}</span>
          </div>
          <button className="tenant-chip" onClick={onOpenSettings} title="Configure API URL, tenant, and admin key">
            <Settings2 size={13} />
            <span>{tenantId || 'default'}</span>
          </button>
        </div>
      </div>
    </aside>
  );
}
