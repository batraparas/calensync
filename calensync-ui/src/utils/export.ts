import * as XLSX from 'xlsx';
import jsPDF from 'jspdf';
import autoTable from 'jspdf-autotable';

export type RowRecord = Record<string, unknown>;

export function toRows(data: unknown): RowRecord[] {
  if (Array.isArray(data)) {
    return data.map((item) => (item && typeof item === 'object' ? (item as RowRecord) : { value: item }));
  }
  if (data && typeof data === 'object') {
    return [data as RowRecord];
  }
  return [{ value: data }];
}

function stringifyCell(v: unknown): string {
  if (v === null || v === undefined) return '';
  if (typeof v === 'object') return JSON.stringify(v);
  return String(v);
}

function neutralizeFormula(s: string): string {
  return /^[=+\-@\t\r]/.test(s) ? `'${s}` : s;
}

export function exportJson(data: unknown, filename = 'calensync-export.json') {
  const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
  triggerDownload(blob, filename);
}

export function exportCsv(data: unknown, filename = 'calensync-export.csv') {
  const rows = toRows(data);
  const keys = Array.from(new Set(rows.flatMap((r) => Object.keys(r))));
  const esc = (v: unknown) => `"${neutralizeFormula(stringifyCell(v)).replace(/"/g, '""')}"`;
  const csv = '\uFEFF' + [keys.map(esc).join(','), ...rows.map((r) => keys.map((k) => esc(r[k])).join(','))].join('\r\n');
  triggerDownload(new Blob([csv], { type: 'text/csv;charset=utf-8' }), filename);
}

export function exportXlsx(data: unknown, title = 'CalenSync', filename = 'calensync-export.xlsx') {
  const rows = toRows(data).map((row) => {
    const clean: Record<string, string> = {};
    for (const [k, v] of Object.entries(row)) {
      clean[neutralizeFormula(k)] = neutralizeFormula(stringifyCell(v));
    }
    return clean;
  });
  const ws = XLSX.utils.json_to_sheet(rows);
  const wb = XLSX.utils.book_new();
  const sheetName = title.replace(/[:\\/?*[\]]/g, ' ').trim().slice(0, 31) || 'CalenSync';
  XLSX.utils.book_append_sheet(wb, ws, sheetName);
  XLSX.writeFile(wb, filename);
}

export function exportPdf(data: unknown, title = 'CalenSync Report', meta = '', filename = 'calensync-export.pdf') {
  const doc = new jsPDF({ orientation: 'landscape', unit: 'pt', format: 'a4' });
  doc.setFontSize(16);
  doc.setTextColor(15, 23, 42);
  doc.text(title, 40, 42);

  doc.setFontSize(9);
  doc.setTextColor(100, 116, 139);
  doc.text(`Generated: ${new Date().toISOString()}${meta ? '  |  ' + meta : ''}`, 40, 58);

  const rows = toRows(data);
  const keys = Array.from(new Set(rows.flatMap((r) => Object.keys(r))));
  const body = rows.map((r) => keys.map((k) => stringifyCell(r[k])));

  autoTable(doc, {
    startY: 74,
    head: [keys],
    body,
    styles: { fontSize: 8, cellPadding: 6, overflow: 'linebreak' },
    headStyles: { fillColor: [2, 132, 199], textColor: 255 },
  });

  doc.save(filename);
}

export function toMarkdown(data: unknown): string {
  const rows = toRows(data);
  const keys = Array.from(new Set(rows.flatMap((r) => Object.keys(r))));
  const head = `| ${keys.join(' | ')} |`;
  const sep = `| ${keys.map(() => '---').join(' | ')} |`;
  const body = rows.map((r) => `| ${keys.map((k) => stringifyCell(r[k])).join(' | ')} |`);
  return [head, sep, ...body].join('\n');
}

export function buildCurl(method: string, url: string, hdrs: Record<string, string>, body?: string): string {
  const sq = (s: string) => `'${s.replace(/'/g, "'\\''")}'`;
  const parts = [`curl -X ${method}`];
  for (const [k, v] of Object.entries(hdrs)) {
    const safeVal = k.toLowerCase() === 'x-admin-api-key' ? '$CALENSYNC_ADMIN_API_KEY' : v;
    parts.push(`-H ${sq(`${k}: ${safeVal}`)}`);
  }
  if (body !== undefined) {
    parts.push(`-d ${sq(body)}`);
  }
  parts.push(sq(url));
  return parts.join(' ');
}

export async function hmacSha256Hex(secret: string, message: string): Promise<string> {
  if (!window.crypto?.subtle) {
    throw new Error('Web Crypto API requires HTTPS or http://localhost');
  }
  const enc = new TextEncoder();
  const key = await window.crypto.subtle.importKey('raw', enc.encode(secret), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
  const sig = await window.crypto.subtle.sign('HMAC', key, enc.encode(message));
  return 'sha256=' + Array.from(new Uint8Array(sig)).map((b) => b.toString(16).padStart(2, '0')).join('');
}

function triggerDownload(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}
