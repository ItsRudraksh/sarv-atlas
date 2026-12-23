# SarvAtlas — Sarv Biolabs Trade Intelligence Platform

**SarvAtlas** is the internal trade intelligence, portfolio cross-sell, competitor benchmarking, billing reconciliation, and executive reporting platform built for **Sarv Biolabs Private Limited**, hosted at `https://atlas.sarvbiolabs.com`.

## Architecture (Zero-Docker Production Stack)
- **Frontend**: React 19 + TypeScript + Vite 6 + Tailwind CSS v4 + shadcn/ui + TanStack Table + ECharts 6.
- **Backend**: Java 21 / Spring Boot 3.5.9 (`127.0.0.1:8090`, systemd `atlas-api.service`).
- **Analytics Engine**: Embedded DuckDB 1.5.6 querying ZSTD-compressed Parquet datasets (`/var/lib/atlas/parquet`) with strict RFC-4180 streaming ingestion (`fastexcel` → DuckDB).
- **Database & Auth**: PostgreSQL 16 (`127.0.0.1:5432`, Flyway migrations), Argon2id password hashing, JDBC `HttpOnly; Secure; SameSite=Strict` sessions, CSRF protection, and hierarchical RBAC + platform feature gates.
- **Reverse Proxy & TLS**: Caddy automatic HTTPS (`atlas.sarvbiolabs.com`, coexisting with `welcome.sarvbiolabs.com`).
- **CI/CD**: GitHub Actions (`.github/workflows/deploy-vps.yml`) verifies frontend + backend tests on every push to `main` and auto-deploys to the Hostinger VPS via a dedicated self-hosted runner.

## Key Modules
- **Directory & Explorer**: Multi-workbook search across 1M+ customs shipment rows, Indian number formatting (`Cr` / `L`), smart/exact/regex search, and virtualized inspection.
- **Portfolio Hub**: 34-molecule Sarv Biolabs API & intermediate catalog with market share, pricing bands, and cross-sell opportunity scoring.
- **Competitor Benchmarking**: Head-to-head exporter comparisons, subsidiary rollups, Sankey country flows, and country gap detection.
- **Executive Report Studio**: 1-click `.docx`, `.pdf`, `.xlsx`, and `.csv` briefs branded for Sarv Biolabs with SHA-256 query lineage.
- **Quality & Reconciliation**: Data-quality diagnostics and internal billing vs. customs export reconciliation.
- **Access Control & Feature Gates**: Team user management, granular permission toggles, and platform-wide module switches.

## Local Development Commands
```bash
# Frontend (Node 22)
npm ci
npm run dev          # Vite dev server
npm run test         # Vitest unit test suite
npm run build        # Typecheck + Vite build + SHA-384 SRI check

# Backend (Java 21 + Maven)
cd backend
mvn -B test          # Spring Boot JUnit integration tests
mvn -B package       # Build executable JAR
```

## Production Deployment
See [`deploy/vps-v4/DEPLOYMENT-V4.md`](deploy/vps-v4/DEPLOYMENT-V4.md) for the Ubuntu 22.04 native installer (`install-atlas-v4.sh`), redeploy script (`update-atlas-v4.sh`), and nightly backup cron (`backup-atlas.sh`).
