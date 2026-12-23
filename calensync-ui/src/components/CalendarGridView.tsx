import { useEffect, useState } from 'react';
import {
  AlertTriangle,
  ChevronLeft,
  ChevronRight,
  Clock,
  Info,
  Loader2,
  RefreshCw,
  Search,
  XCircle,
} from 'lucide-react';
import type { RunApiFn } from '../App';
import type { ApiConfig, DayWindowResponse } from '../lib/api';
import { PRESET_DATASETS, getBaseUrl, getTenantHeaders } from '../lib/api';

interface CalendarGridViewProps {
  config: ApiConfig;
  runApi: RunApiFn;
}

interface MonthError {
  kind: 'warn' | 'info' | 'err';
  message: string;
}

const WEEKDAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
// In-memory cache survives switching tabs so revisiting a month costs 0 requests.
const monthCache = new Map<string, Record<string, DayWindowResponse>>();

function pad(n: number) {
  return String(n).padStart(2, '0');
}

export default function CalendarGridView({ config, runApi }: CalendarGridViewProps) {
  const [datasetInput, setDatasetInput] = useState('TARGET2-EUR');
  const [activeDataset, setActiveDataset] = useState('TARGET2-EUR');
  const [year, setYear] = useState(2026);
  const [month, setMonth] = useState(11); // 0-indexed: 11 = December
  const [selectedDate, setSelectedDate] = useState('2026-12-25');
  const [days, setDays] = useState<Record<string, DayWindowResponse>>({});
  const [loadingMonth, setLoadingMonth] = useState(false);
  const [monthError, setMonthError] = useState<MonthError | null>(null);
  const [reloadTick, setReloadTick] = useState(0);
  const [busyAction, setBusyAction] = useState<'day' | 'cutoff' | null>(null);

  const monthLabel = new Date(year, month, 1).toLocaleString('en-US', { month: 'long', year: 'numeric' });
  const daysInMonth = new Date(year, month + 1, 0).getDate();
  // Monday-first offset
  const firstDow = (new Date(year, month, 1).getDay() + 6) % 7;

  useEffect(() => {
    const ds = activeDataset.trim();
    if (!ds) {
      setDays({});
      setMonthError(null);
      setLoadingMonth(false);
      return;
    }

    const base = getBaseUrl(config);
    const tenant = config.tenantId.trim() || 'default';
    const cacheKey = `${base}|${tenant}|${ds}|${year}-${pad(month + 1)}`;
    const cached = monthCache.get(cacheKey);
    if (cached && reloadTick === 0) {
      setDays(cached);
      setMonthError(null);
      setLoadingMonth(false);
      return;
    }

    const controller = new AbortController();
    setLoadingMonth(true);
    setMonthError(null);
    setDays({});

    (async () => {
      const map: Record<string, DayWindowResponse> = {};
      let firstError: MonthError | null = null;
      const headers = getTenantHeaders(config);

      const fetches = Array.from({ length: daysInMonth }, (_, i) => {
        const dateStr = `${year}-${pad(month + 1)}-${pad(i + 1)}`;
        return fetch(`${base}/api/v1/calendars/${encodeURIComponent(ds)}/days/${dateStr}`, {
          headers,
          signal: controller.signal,
        })
          .then(async (r) => {
            if (!r.ok) {
              if (!firstError) {
                if (r.status === 429) {
                  const retry = r.headers.get('Retry-After');
                  firstError = {
                    kind: 'warn',
                    message: `Rate limit reached (HTTP 429). Retry${retry ? ` in ${retry}s` : ' shortly'}.`,
                  };
                } else if (r.status === 404) {
                  firstError = {
                    kind: 'info',
                    message: `Dataset "${ds}" is not synced yet (HTTP 404). Sync it in Global Sync or choose another preset.`,
                  };
                } else {
                  firstError = {
                    kind: 'err',
                    message: `Failed to load calendar data (HTTP ${r.status}).`,
                  };
                }
              }
              return null;
            }
            return (await r.json()) as DayWindowResponse;
          })
          .then((d) => {
            if (d) map[dateStr] = d;
          })
          .catch((err) => {
            if ((err as Error)?.name !== 'AbortError' && !firstError) {
              firstError = {
                kind: 'err',
                message: 'Network error — check API Base URL and backend status.',
              };
            }
          });
      });

      await Promise.all(fetches);
      if (controller.signal.aborted) return;

      if (Object.keys(map).length > 0) {
        if (!firstError) monthCache.set(cacheKey, map);
        setDays(map);
      }
      if (firstError) setMonthError(firstError);
      setLoadingMonth(false);
    })();

    return () => controller.abort();
  }, [config.baseUrl, config.tenantId, activeDataset, year, month, daysInMonth, reloadTick]);

  const commitDataset = (next: string) => {
    const trimmed = next.trim();
    setDatasetInput(next);
    setReloadTick(0);
    if (trimmed) setActiveDataset(trimmed);
  };

  const inspectDay = async (dateStr: string) => {
    const ds = datasetInput.trim() || activeDataset.trim();
    if (!ds) return;
    setActiveDataset(ds);
    setSelectedDate(dateStr);
    setBusyAction('day');
    try {
      await runApi(
        `Day: ${ds} (${dateStr})`,
        'GET',
        `/api/v1/calendars/${encodeURIComponent(ds)}/days/${dateStr}`,
      );
    } finally {
      setBusyAction(null);
    }
  };

  const checkCutOff = async () => {
    const ds = datasetInput.trim() || activeDataset.trim();
    if (!ds) return;
    setActiveDataset(ds);
    setBusyAction('cutoff');
    try {
      await runApi(
        `Cut-Off: ${ds}`,
        'GET',
        `/api/v1/calendars/${encodeURIComponent(ds)}/cut-off`,
      );
    } finally {
      setBusyAction(null);
    }
  };

  const retryMonth = () => {
    const base = getBaseUrl(config);
    const tenant = config.tenantId.trim() || 'default';
    monthCache.delete(`${base}|${tenant}|${activeDataset.trim()}|${year}-${pad(month + 1)}`);
    setReloadTick((t) => t + 1);
  };

  const shiftMonth = (delta: number) => {
    const d = new Date(year, month + delta, 1);
    setReloadTick(0);
    setYear(d.getFullYear());
    setMonth(d.getMonth());
  };

  const holidayCount = Object.values(days).filter((d) => d.dayType === 'HOLIDAY').length;
  const halfDayCount = Object.values(days).filter((d) => d.dayType === 'HALF_DAY').length;
  const openCount = Object.values(days).filter((d) => d.dayType === 'BUSINESS_DAY').length;

  return (
    <section className="panel fade-in">
      <div className="panel-head">
        <div>
          <h2>Interactive Clearing Calendar</h2>
          <span className="meta">Click any date to inspect live cut-off, ETag, and export.</span>
        </div>
        <div className="calendar-toolbar">
          <div className="dataset-picker">
            <Search size={14} />
            <input
              id="dayDataset"
              value={datasetInput}
              onChange={(e) => setDatasetInput(e.target.value)}
              onBlur={() => {
                if (datasetInput.trim()) commitDataset(datasetInput);
              }}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && datasetInput.trim()) commitDataset(datasetInput);
              }}
              list="datasetPresets"
              placeholder="TARGET2-EUR / CC-US"
            />
            <datalist id="datasetPresets">
              {PRESET_DATASETS.map((p) => (
                <option key={p.key} value={p.key}>{p.label}</option>
              ))}
            </datalist>
          </div>
          <button
            id="lookupDayBtn"
            className="btn primary sm"
            disabled={busyAction !== null}
            onClick={() => inspectDay(selectedDate)}
          >
            {busyAction === 'day' ? <Loader2 size={14} className="spin" /> : null}
            Inspect Selected
          </button>
          <button
            id="lookupCutoffBtn"
            className="btn ghost sm"
            disabled={busyAction !== null}
            onClick={checkCutOff}
          >
            {busyAction === 'cutoff' ? <Loader2 size={14} className="spin" /> : <Clock size={14} />}
            Live Cut-Off
          </button>
        </div>
      </div>

      <div className="chip-row">
        {PRESET_DATASETS.slice(0, 7).map((p) => (
          <button
            key={p.key}
            className={`chip ${activeDataset.toUpperCase() === p.key ? 'active' : ''}`}
            onClick={() => commitDataset(p.key)}
          >
            {p.key}
          </button>
        ))}
      </div>

      <div className="cal-nav">
        <button className="btn ghost sm" onClick={() => shiftMonth(-1)} aria-label="Previous month">
          <ChevronLeft size={15} />
        </button>
        <strong>{monthLabel}</strong>
        <button className="btn ghost sm" onClick={() => shiftMonth(1)} aria-label="Next month">
          <ChevronRight size={15} />
        </button>
        <div className="legend">
          <span className="legend-item open">Open ({openCount})</span>
          <span className="legend-item half">Half-Day ({halfDayCount})</span>
          <span className="legend-item holiday">Holiday ({holidayCount})</span>
          <span className="legend-item weekend">Weekend</span>
        </div>
      </div>

      {monthError && (
        <div className={`state-banner ${monthError.kind}`} role="alert">
          <span className="state-banner-body">
            {monthError.kind === 'warn' ? (
              <AlertTriangle size={15} />
            ) : monthError.kind === 'info' ? (
              <Info size={15} />
            ) : (
              <XCircle size={15} />
            )}
            <span>{monthError.message}</span>
          </span>
          <button className="btn ghost sm" onClick={retryMonth}>
            <RefreshCw size={13} /> Retry
          </button>
        </div>
      )}

      <div className="cal-grid">
        {WEEKDAYS.map((w) => (
          <div key={w} className="cal-weekday">{w}</div>
        ))}
        {Array.from({ length: firstDow }).map((_, i) => (
          <div key={`empty-${i}`} className="cal-cell empty" />
        ))}
        {loadingMonth
          ? Array.from({ length: daysInMonth }, (_, i) => (
              <div key={`sk-${i}`} className="cal-cell skeleton" aria-hidden="true" />
            ))
          : Array.from({ length: daysInMonth }, (_, i) => {
              const dayNum = i + 1;
              const dateStr = `${year}-${pad(month + 1)}-${pad(dayNum)}`;
              const info = days[dateStr];
              const cls = info ? info.dayType.toLowerCase() : 'unknown';
              const isSelected = dateStr === selectedDate;
              return (
                <button
                  key={dateStr}
                  className={`cal-cell ${cls} ${isSelected ? 'selected' : ''}`}
                  onClick={() => inspectDay(dateStr)}
                  title={info?.note || info?.dayType || dateStr}
                >
                  <span className="cal-num">{dayNum}</span>
                  {info?.note && info.dayType !== 'WEEKEND' && <span className="cal-note">{info.note}</span>}
                  {info?.dayType === 'HALF_DAY' && info.effectiveCutOff && (
                    <span className="cal-cut mono">{String(info.effectiveCutOff).slice(0, 5)}</span>
                  )}
                </button>
              );
            })}
      </div>
    </section>
  );
}
