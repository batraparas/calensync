let lastPayload = null;
let lastCurl = '';

const $ = (id) => document.getElementById(id);

function baseUrl() {
  return $('apiBase').value.trim().replace(/\/+$/, '');
}

function headers(includeAdmin = false) {
  const h = { 'X-Tenant-Id': $('tenantId').value.trim() || 'default' };
  if (includeAdmin) {
    const key = $('adminKey').value.trim();
    if (key) h['X-Admin-Api-Key'] = key;
  }
  return h;
}

function toCurl(method, url, hdrs, body) {
  const sq = (s) => `'${String(s).replace(/'/g, "'\\''")}'`;
  const parts = [`curl -X ${method}`];
  Object.entries(hdrs || {}).forEach(([k, v]) => {
    const safeVal = k.toLowerCase() === 'x-admin-api-key' ? '$CALENSYNC_ADMIN_API_KEY' : v;
    parts.push(`-H ${sq(`${k}: ${safeVal}`)}`);
  });
  if (body !== undefined) parts.push(`-d ${sq(body)}`);
  parts.push(sq(url));
  return parts.join(' ');
}

async function callApi(method, path, { admin = false, body = undefined, extraHeaders = {} } = {}) {
  const url = `${baseUrl()}${path}`;
  const hdrs = { ...headers(admin), ...extraHeaders };
  if (body !== undefined && !hdrs['Content-Type']) {
    hdrs['Content-Type'] = 'application/json';
  }
  lastCurl = toCurl(method, url, hdrs, body);

  const started = performance.now();
  try {
    const resp = await fetch(url, { method, headers: hdrs, body });
    const ms = (performance.now() - started).toFixed(1);
    const text = await resp.text();
    let parsed = text;
    try { parsed = text ? JSON.parse(text) : {}; } catch {}
    lastPayload = parsed;

    const etag = resp.headers.get('ETag') || '—';
    const corr = resp.headers.get('X-Correlation-Id') || '—';
    $('responseMeta').textContent = `HTTP ${resp.status} · ${ms} ms · ETag: ${etag} · Correlation-Id: ${corr}`;
    $('resultOutput').textContent = typeof parsed === 'string' ? parsed : JSON.stringify(parsed, null, 2);
  } catch (err) {
    $('responseMeta').textContent = 'Request failed (check API URL & CORS)';
    $('resultOutput').textContent = String(err);
  }
}

async function checkHealth() {
  const pill = $('healthStatus');
  try {
    const r = await fetch(`${baseUrl()}/actuator/health`);
    const data = await r.json();
    const up = data.status === 'UP';
    pill.className = `status-pill ${up ? 'up' : 'down'}`;
    pill.lastElementChild.textContent = up ? 'API UP' : `API ${data.status}`;
  } catch {
    pill.className = 'status-pill down';
    pill.lastElementChild.textContent = 'API Offline';
  }
}

function flattenForCsv(obj) {
  if (Array.isArray(obj)) return obj;
  if (obj && typeof obj === 'object') return [obj];
  return [{ value: obj }];
}

function downloadFile(filename, content, mime) {
  const blob = new Blob([content], { type: mime });
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = filename;
  a.click();
  URL.revokeObjectURL(a.href);
}

function toCsv(rows) {
  const keys = [...new Set(rows.flatMap((r) => Object.keys(r || {})))];
  const esc = (v) => {
    let s = v === null || v === undefined ? '' : (typeof v === 'object' ? JSON.stringify(v) : String(v));
    if (/^[=+\-@\t\r]/.test(s)) s = "'" + s; // Neutralize Excel formula injection
    return `"${s.replace(/"/g, '""')}"`;
  };
  return [keys.map(esc).join(','), ...rows.map((r) => keys.map((k) => esc(r[k])).join(','))].join('\r\n');
}

function toMarkdown(rows) {
  const keys = [...new Set(rows.flatMap((r) => Object.keys(r || {})))];
  const head = `| ${keys.join(' | ')} |`;
  const sep = `| ${keys.map(() => '---').join(' | ')} |`;
  const body = rows.map((r) => `| ${keys.map((k) => {
    const v = r[k];
    return v === null || v === undefined ? '' : (typeof v === 'object' ? JSON.stringify(v) : String(v));
  }).join(' | ')} |`);
  return [head, sep, ...body].join('\n');
}

async function hmacSha256Hex(secret, message) {
  const enc = new TextEncoder();
  const key = await crypto.subtle.importKey('raw', enc.encode(secret), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
  const sig = await crypto.subtle.sign('HMAC', key, enc.encode(message));
  return 'sha256=' + Array.from(new Uint8Array(sig)).map((b) => b.toString(16).padStart(2, '0')).join('');
}

// Tabs
document.querySelectorAll('.tab').forEach((btn) => {
  btn.addEventListener('click', () => {
    document.querySelectorAll('.tab').forEach((t) => t.classList.remove('active'));
    document.querySelectorAll('.panel').forEach((p) => p.classList.remove('active'));
    btn.classList.add('active');
    $(btn.dataset.tab).classList.add('active');
  });
});

// Actions
$('checkHealthBtn').addEventListener('click', checkHealth);
$('lookupDayBtn').addEventListener('click', () => {
  callApi('GET', `/api/v1/calendars/${encodeURIComponent($('dayDataset').value.trim())}/days/${$('dayDate').value}`);
});
$('lookupCutoffBtn').addEventListener('click', () => {
  callApi('GET', `/api/v1/calendars/${encodeURIComponent($('dayDataset').value.trim())}/cut-off`);
});
$('calcValueDateBtn').addEventListener('click', () => {
  const q = new URLSearchParams({
    source: $('srcCal').value.trim(),
    target: $('dstCal').value.trim(),
    settlementDays: $('settlementDays').value,
    zoneId: $('zoneId').value.trim(),
    cutOffTime: $('cutOffTime').value.trim(),
    submittedAt: $('submittedAt').value.trim(),
  });
  callApi('GET', `/api/v1/corridors/value-date?${q.toString()}`);
});
$('diffBtn').addEventListener('click', () => {
  const q = new URLSearchParams({
    fromVersion: $('fromVer').value.trim(),
    toVersion: $('toVer').value.trim(),
  });
  callApi('GET', `/api/v1/calendars/${encodeURIComponent($('diffDataset').value.trim())}/diff?${q.toString()}`);
});
$('syncOneRangeBtn').addEventListener('click', () => {
  const q = new URLSearchParams({
    startYear: $('syncStartYear').value,
    yearsAhead: $('syncYearsAhead').value,
  });
  callApi('POST', `/api/v1/admin/sync/countries/${encodeURIComponent($('syncCountry').value.trim())}/range?${q.toString()}`, { admin: true });
});
$('syncAllYearBtn').addEventListener('click', () => {
  callApi('POST', `/api/v1/admin/sync/all-countries?year=${encodeURIComponent($('syncStartYear').value)}`, { admin: true });
});
$('syncAllRangeBtn').addEventListener('click', () => {
  const q = new URLSearchParams({
    startYear: $('syncStartYear').value,
    yearsAhead: $('syncYearsAhead').value,
  });
  callApi('POST', `/api/v1/admin/sync/all-countries/range?${q.toString()}`, { admin: true });
});
$('statsBtn').addEventListener('click', () => {
  callApi('GET', '/api/v1/admin/sync/stats', { admin: true });
});
$('sendWebhookBtn').addEventListener('click', async () => {
  const payload = $('whPayload').value;
  const sig = await hmacSha256Hex($('whSecret').value, payload);
  callApi('POST', `/api/v1/webhooks/calendars/${encodeURIComponent($('whDataset').value.trim())}`, {
    body: payload,
    extraHeaders: { 'X-CalenSync-Signature': sig },
  });
});

// Exports
$('exportJsonBtn').addEventListener('click', () => {
  if (!lastPayload) return;
  downloadFile('calensync-export.json', JSON.stringify(lastPayload, null, 2), 'application/json');
});
$('exportCsvBtn').addEventListener('click', () => {
  if (!lastPayload) return;
  const bom = '\uFEFF'; // UTF-8 BOM so Excel opens cleanly
  downloadFile('calensync-export.csv', bom + toCsv(flattenForCsv(lastPayload)), 'text/csv;charset=utf-8');
});
$('exportMdBtn').addEventListener('click', async () => {
  if (!lastPayload) return;
  await navigator.clipboard.writeText(toMarkdown(flattenForCsv(lastPayload)));
  $('responseMeta').textContent += ' · Markdown copied!';
});
$('exportPdfBtn').addEventListener('click', () => window.print());
$('copyCurlBtn').addEventListener('click', async () => {
  if (!lastCurl) return;
  await navigator.clipboard.writeText(lastCurl);
  $('responseMeta').textContent += ' · cURL copied!';
});

checkHealth();
