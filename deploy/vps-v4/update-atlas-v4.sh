#!/usr/bin/env bash
# ==============================================================================
# Atlas Platform V4 — Clean Production Redeploy Helper (from main branch)
# Pulls latest code, rebuilds backend JAR + React SPA, refreshes permissions,
# and restarts atlas-api.service + reloads Caddy without touching /etc/atlas/bootstrap.env
# or PostgreSQL / Parquet data in /var/lib/atlas.
# ==============================================================================
set -euo pipefail

if [[ "${EUID}" -ne 0 ]]; then
  echo "[ERROR] Run as root: sudo bash /opt/atlas/deploy/vps-v4/update-atlas-v4.sh" >&2
  exit 1
fi

INSTALL_DIR="/opt/atlas"
BRANCH="${1:-main}"

cd "${INSTALL_DIR}"
echo "[1/5] Pulling latest ${BRANCH} from origin..."
git fetch origin
git checkout "${BRANCH}"
git pull --ff-only origin "${BRANCH}"

echo "[2/5] Rebuilding Spring Boot backend JAR..."
(
  cd "${INSTALL_DIR}/backend"
  mvn -B -DskipTests clean package
)
JAR_PATH="$(find "${INSTALL_DIR}/backend/target" -maxdepth 1 -type f -name '*.jar' ! -name '*.original' | head -n 1)"
install -o atlas -g atlas -m 0750 "${JAR_PATH}" "${INSTALL_DIR}/atlas-backend.jar"

echo "[3/5] Rebuilding React 19 frontend dist/..."
npm ci
npm run build
chown -R atlas:atlas "${INSTALL_DIR}/dist"
chmod o+rx "${INSTALL_DIR}"
chmod -R a+rX "${INSTALL_DIR}/dist"

echo "[4/5] Refreshing systemd + Caddy config and restarting services..."
install -m 0644 "${INSTALL_DIR}/deploy/vps-v4/atlas-api.service" /etc/systemd/system/atlas-api.service
systemctl daemon-reload
systemctl restart atlas-api.service

if systemctl is-active --quiet caddy; then
  install -d -m 0755 /etc/caddy/conf.d
  install -m 0644 "${INSTALL_DIR}/deploy/vps-v4/Caddyfile.atlas.sarvbiolabs.com" /etc/caddy/conf.d/atlas.sarvbiolabs.com.caddy
  caddy validate --config /etc/caddy/Caddyfile
  systemctl reload caddy
fi

echo "[5/5] Verifying live API..."
for i in $(seq 1 20); do
  if curl -fsS http://127.0.0.1:8090/api/v1/auth/me >/dev/null 2>&1; then
    echo "  -> Atlas API is live on 127.0.0.1:8090!"
    break
  fi
  sleep 1
done

curl -sI https://atlas.sarvbiolabs.com/ | head -n 5
curl -s https://atlas.sarvbiolabs.com/api/v1/auth/me && echo ""
