# CalenSync Studio (Optional Standalone UI)

A **completely separate, zero-build, optional** developer UI for visually querying CalenSync APIs and exporting results as **JSON**, **CSV (Excel-ready with UTF-8 BOM)**, **Markdown**, **PDF (Print Report)**, or **cURL**.

> **Zero impact on the backend:** Maven builds and headless deployments never depend on `calensync-ui/`.

## How to Run (Optional)

### Option A — Docker Compose (`ui` profile)
```bash
docker compose --profile ui up -d
# Open http://localhost:3000
```

### Option B — Python / Any Static Server
```bash
cd calensync-ui
python -m http.server 3000
# Open http://localhost:3000
```

### Option C — Directly in Browser
Open `calensync-ui/index.html` (or serve on `http://localhost:3000` / `http://localhost:5173` / `http://127.0.0.1:5500` which are pre-allowed in `CorsConfig`).

## Included Screens
- **Day Lookup & Live Cut-Off Check** (displays `ETag`, `X-Correlation-Id`, latency)
- **Cross-Border Value-Date Calculator** (`T+N`, timezone, cut-off rollover)
- **Calendar Version Diff Viewer**
- **Admin Sync Console** (1 country / all 204 countries, configurable multi-year horizon, stats)
- **Webhook HMAC-SHA256 Tester** (signs payloads in-browser using Web Crypto API)
