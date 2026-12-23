# CalenSync Studio (Optional React + Vite + TypeScript UI)

A **completely separate, optional** React + Vite + TypeScript frontend for visually querying every CalenSync API and exporting results as real **`.xlsx` (Excel)**, **`.pdf` (PDF Report)**, **`.json`**, **`.csv` (UTF-8 BOM, formula-neutralized)**, **Markdown**, or **cURL**.

> **Zero impact on the backend:** Maven builds and headless deployments never require Node or `calensync-ui/`.

## Run in Development
```bash
cd calensync-ui
npm install
npm run dev
# Open http://localhost:3000
```

## Build & Serve via Docker Compose (`ui` profile)
```bash
cd calensync-ui
npm install && npm run build
cd ..
docker compose --profile ui up -d
# Open http://localhost:3000
```

## Features
- **Overview** — quick links to Actuator Health, Prometheus Metrics, Targets, and Grafana Dashboard
- **Day & Live Cut-Off Lookup** — clearing calendars & 204 country datasets (`ETag`, `X-Correlation-Id`, latency)
- **Cross-Border Value-Date Calculator** — `T+N`, timezone, cut-off rollover, skipped days
- **Calendar Version Diff Viewer** — compare immutable calendar versions
- **Admin Sync Console** — 1 country / all 204 countries, configurable multi-year range, live stats
- **Webhook HMAC-SHA256 Tester** — in-browser Web Crypto signing (HTTPS / `localhost`)
- **Exports** — real **`.xlsx`**, real **`.pdf`**, **`.json`**, **`.csv`**, **Markdown**, and redacted **cURL**
