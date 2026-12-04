#!/usr/bin/env bash
# Starts the ML service, the backend and the frontend for local development.
# Each service runs in the background; logs go to logs/ and all of them stop together on Ctrl+C.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOG_DIR="$ROOT/logs"
mkdir -p "$LOG_DIR"

step() { printf '==> %s\n' "$1"; }
fail() { printf 'Error: %s\n' "$1" >&2; exit 1; }

step 'Checking prerequisites'

[ -f "$ROOT/.env" ] || fail "No .env file at the repository root. Copy .env.example to .env and fill it in."

if ! (exec 3<>/dev/tcp/127.0.0.1/3306) 2>/dev/null; then
  fail "Nothing is listening on port 3306. Start MySQL first, or run 'docker compose up -d mysql'."
fi
exec 3>&- 2>/dev/null || true
echo "MySQL is listening on port 3306."

[ -f "$ROOT/database/seed/users.csv" ] || fail "No seed data found. Run: python scripts/generate_seed_data.py"
echo "Seed data is present."

if [ -x "$ROOT/ml-service/.venv/Scripts/python.exe" ]; then
  ML_PYTHON="$ROOT/ml-service/.venv/Scripts/python.exe"
elif [ -x "$ROOT/ml-service/.venv/bin/python" ]; then
  ML_PYTHON="$ROOT/ml-service/.venv/bin/python"
else
  fail "The ML service virtual environment is missing. Run: python -m venv ml-service/.venv && ml-service/.venv/bin/pip install -r ml-service/requirements.txt"
fi

[ -d "$ROOT/frontend/node_modules" ] || fail "Frontend dependencies are missing. Run: npm --prefix frontend install"

PIDS=()
cleanup() {
  echo
  step 'Stopping services'
  for pid in "${PIDS[@]}"; do
    kill "$pid" 2>/dev/null || true
  done
  wait 2>/dev/null || true
}
trap cleanup EXIT INT TERM

step 'Starting the ML service on port 8000'
( cd "$ROOT/ml-service" && "$ML_PYTHON" -m uvicorn app.main:app --port 8000 ) > "$LOG_DIR/ml-service.log" 2>&1 &
PIDS+=($!)

step 'Starting the backend on port 8080'
( cd "$ROOT/backend" && ./mvnw -q spring-boot:run ) > "$LOG_DIR/backend.log" 2>&1 &
PIDS+=($!)

step 'Starting the frontend on port 5173'
( cd "$ROOT/frontend" && npm run dev ) > "$LOG_DIR/frontend.log" 2>&1 &
PIDS+=($!)

cat <<'BANNER'

Services are starting. The backend takes around 30 seconds on a cold start.

  Frontend    http://localhost:5173
  Backend     http://localhost:8080
  Swagger UI  http://localhost:8080/swagger-ui.html
  ML service  http://localhost:8000/docs

Logs are in logs/. Press Ctrl+C to stop everything.
BANNER

wait
