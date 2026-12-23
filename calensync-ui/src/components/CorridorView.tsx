import { useState } from 'react';
import { ArrowRight, Loader2 } from 'lucide-react';
import type { RunApiFn } from '../App';

interface CorridorViewProps {
  runApi: RunApiFn;
}

interface ValueDatePayload {
  valueDate: string;
  submissionDate: string;
  rolledDueToCutOff: boolean;
  nonBusinessDaysSkipped: number;
  skipReasons: string[];
  versionSummary: string;
}

const CORRIDOR_PRESETS = [
  { label: 'EUR → INR (T+1)', src: 'TARGET2-EUR', dst: 'RBI-INR', days: '1', zone: 'Europe/Berlin', cut: '15:00' },
  { label: 'US → DE (T+1)', src: 'CC-US', dst: 'CC-DE', days: '1', zone: 'America/New_York', cut: '14:00' },
  { label: 'US → GB (T+2)', src: 'CC-US', dst: 'CC-GB', days: '2', zone: 'America/New_York', cut: '16:00' },
];

export default function CorridorView({ runApi }: CorridorViewProps) {
  const [srcCal, setSrcCal] = useState('TARGET2-EUR');
  const [dstCal, setDstCal] = useState('RBI-INR');
  const [settlementDays, setSettlementDays] = useState('1');
  const [zoneId, setZoneId] = useState('Europe/Berlin');
  const [cutOffTime, setCutOffTime] = useState('15:00');
  const [submittedAt, setSubmittedAt] = useState('2026-12-24T12:00:00Z');
  const [vd, setVd] = useState<ValueDatePayload | null>(null);
  const [busy, setBusy] = useState(false);

  const calculate = async () => {
    setVd(null);
    setBusy(true);
    try {
      const q = new URLSearchParams({
        source: srcCal.trim(),
        target: dstCal.trim(),
        settlementDays,
        zoneId: zoneId.trim(),
        cutOffTime: cutOffTime.trim(),
        submittedAt: submittedAt.trim(),
      });
      const res = await runApi(
        `Value Date: ${srcCal} → ${dstCal}`,
        'GET',
        `/api/v1/corridors/value-date?${q.toString()}`,
      );
      if (res.status === 200 && res.data && typeof res.data === 'object') {
        setVd(res.data as ValueDatePayload);
      }
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className="panel fade-in">
      <div className="panel-head">
        <div>
          <h2>Cross-Border Value-Date Engine</h2>
          <span className="meta">Deterministic instant-based cut-off comparison across both clearing calendars.</span>
        </div>
        <div className="chip-row">
          {CORRIDOR_PRESETS.map((p) => (
            <button
              key={p.label}
              className="chip"
              onClick={() => {
                setVd(null);
                setSrcCal(p.src);
                setDstCal(p.dst);
                setSettlementDays(p.days);
                setZoneId(p.zone);
                setCutOffTime(p.cut);
              }}
            >
              {p.label}
            </button>
          ))}
        </div>
      </div>

      <div className="form-grid">
        <div className="field">
          <label htmlFor="srcCal">Source Calendar</label>
          <input id="srcCal" value={srcCal} onChange={(e) => setSrcCal(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="dstCal">Target Calendar</label>
          <input id="dstCal" value={dstCal} onChange={(e) => setDstCal(e.target.value)} />
        </div>
        <div className="field">
          <span className="field-label" id="settlementDaysLabel">Settlement Lag</span>
          <div className="segmented" role="group" aria-labelledby="settlementDaysLabel">
            {['0', '1', '2', '3'].map((n) => (
              <button key={n} className={settlementDays === n ? 'active' : ''} onClick={() => setSettlementDays(n)}>
                T+{n}
              </button>
            ))}
          </div>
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
        <button id="calcValueDateBtn" className="btn primary" disabled={busy} onClick={calculate}>
          {busy ? <Loader2 size={15} className="spin" /> : null}
          {busy ? 'Calculating…' : 'Calculate Earliest Value Date'}
          {!busy && <ArrowRight size={15} />}
        </button>
      </div>

      {busy && (
        <div className="timeline-card" aria-hidden="true">
          <div className="skeleton-bar lg" style={{ width: 110 }} />
          <div className="skeleton-bar lg" style={{ width: 140 }} />
          <div className="skeleton-bar lg" style={{ width: 90 }} />
          <div className="skeleton-bar lg" style={{ width: 120 }} />
        </div>
      )}

      {!busy && vd && (
        <div className="timeline-card fade-in">
          <div className="timeline-step">
            <span className="meta">Submitted</span>
            <strong className="mono">{vd.submissionDate}</strong>
          </div>
          <ArrowRight size={16} className="muted" />
          <div className="timeline-step">
            <span className="meta">Cut-Off Gate</span>
            <strong className={vd.rolledDueToCutOff ? 'text-warn' : 'text-ok'}>
              {vd.rolledDueToCutOff ? 'Rolled Past Cut-Off' : 'Before Cut-Off'}
            </strong>
          </div>
          <ArrowRight size={16} className="muted" />
          <div className="timeline-step">
            <span className="meta">Skipped Days</span>
            <strong className="mono">{vd.nonBusinessDaysSkipped}</strong>
          </div>
          <ArrowRight size={16} className="muted" />
          <div className="timeline-step highlight">
            <span className="meta">Value Date</span>
            <strong className="mono text-accent">{vd.valueDate}</strong>
          </div>
        </div>
      )}
    </section>
  );
}
