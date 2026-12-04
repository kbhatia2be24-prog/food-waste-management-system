#!/usr/bin/env bash
# Runs every test suite in order and exits non-zero if any of them fails.
# The Selenium end-to-end suite needs all three services running, so it only runs with --e2e.
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
INCLUDE_E2E=0
[ "${1:-}" = "--e2e" ] && INCLUDE_E2E=1

FAILURES=()
step() { printf '\n==> %s\n' "$1"; }

step 'Backend tests (JUnit, Spring Boot Test, MockMvc)'
( cd "$ROOT/backend" && ./mvnw -B test ) || FAILURES+=('backend')

step 'ML service tests (PyTest)'
if [ -x "$ROOT/ml-service/.venv/Scripts/python.exe" ]; then
  ML_PYTHON="$ROOT/ml-service/.venv/Scripts/python.exe"
elif [ -x "$ROOT/ml-service/.venv/bin/python" ]; then
  ML_PYTHON="$ROOT/ml-service/.venv/bin/python"
else
  ML_PYTHON=""
fi

if [ -z "$ML_PYTHON" ]; then
  echo "The ML service virtual environment is missing. Run: python -m venv ml-service/.venv"
  FAILURES+=('ml-service (no virtual environment)')
else
  ( cd "$ROOT/ml-service" && "$ML_PYTHON" -m pytest -q ) || FAILURES+=('ml-service')
fi

if [ "$INCLUDE_E2E" = "1" ]; then
  step 'End-to-end tests (Selenium)'
  ( cd "$ROOT/tests/e2e" && python -m pytest -q ) || FAILURES+=('e2e')
else
  step 'End-to-end tests skipped'
  echo 'Pass --e2e to run them. They need all three services running.'
fi

echo
if [ ${#FAILURES[@]} -gt 0 ]; then
  printf 'Failed suites: %s\n' "$(IFS=', '; echo "${FAILURES[*]}")"
  exit 1
fi
echo 'All test suites passed.'
