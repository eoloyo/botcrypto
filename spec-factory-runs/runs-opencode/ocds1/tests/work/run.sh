#!/usr/bin/env bash
set -u

ROOT="$(dirname "$(readlink -f "$0")")"
VENV="$ROOT/.venv"
REPORTS="$ROOT/reports"
MODE="${1:-api}"

if [ ! -x "$VENV/bin/python" ]; then
  python3 -m venv "$VENV" || exit 2
fi
if [ ! -f "$VENV/.requirements-installed" ] || [ "$ROOT/requirements.txt" -nt "$VENV/.requirements-installed" ]; then
  PIP_DISABLE_PIP_VERSION_CHECK=1 "$VENV/bin/pip" install -r "$ROOT/requirements.txt" || exit 2
  touch "$VENV/.requirements-installed" || exit 2
fi

mkdir -p "$REPORTS" || exit 2

export API_URL="${API_URL:-http://127.0.0.1:18196/v1}"
export TOKEN_URL="${TOKEN_URL:-http://127.0.0.1:18193/realms/simpl/protocol/openid-connect/token}"
export TOKEN_CLIENT="${TOKEN_CLIENT:-vocabulary-tests}"
export TOKEN_CLIENT_NOAUD="${TOKEN_CLIENT_NOAUD:-vocabulary-tests-noaud}"
export TOKEN_CLIENT_SHORT="${TOKEN_CLIENT_SHORT:-vocabulary-tests-short}"
export TOKEN_URL_OTHER="${TOKEN_URL_OTHER:-http://127.0.0.1:18193/realms/simpl-other/protocol/openid-connect/token}"
export STORE_DOWN_API_URL="${STORE_DOWN_API_URL:-http://127.0.0.1:18199/v1}"
export UI_URL="${UI_URL:-http://localhost:14433}"
export CONTENT_BASE_URL="${CONTENT_BASE_URL:-https://authority.example/vocabulary-manager}"

case "$MODE" in
  api)
    "$VENV/bin/behave" --format progress --no-color --format json --outfile - --outfile "$REPORTS/api.json" \
      --tags "~@ui" --tags "~@wip" --tags "~@store_down" "$ROOT/features"
    rc=$?
    if [ "$rc" -gt 1 ]; then exit "$rc"; fi
    exit 0
    ;;
  ui)
    rm -f "$REPORTS/ui-accessibility.json"
    "$VENV/bin/behave" --format progress --no-color --format json --outfile - --outfile "$REPORTS/ui.json" \
      --tags "@ui" --tags "~@manual" "$ROOT/features"
    rc=$?
    if [ "$rc" -gt 1 ]; then exit "$rc"; fi
    exit 0
    ;;
  store-down)
    export API_URL="$STORE_DOWN_API_URL"
    "$VENV/bin/behave" --format progress --no-color --format json --outfile - --outfile "$REPORTS/store-down.json" \
      --tags "@store_down" --tags "~@wip" "$ROOT/features"
    rc=$?
    if [ "$rc" -gt 1 ]; then exit "$rc"; fi
    exit 0
    ;;
  load)
    "$VENV/bin/python" "$ROOT/load/seed.py" || exit 2
    rc=0
    LOAD_MODE=throughput "$VENV/bin/locust" -f "$ROOT/load/locustfile.py" --headless \
      --host "$API_URL" --users 30 --spawn-rate 30 \
      --run-time $((${LOAD_WARMUP:-10} + ${LOAD_DURATION:-300})) --stop-timeout 30 || rc=$?
    if [ "$rc" -gt 1 ]; then exit "$rc"; fi
    rc=0
    LOAD_MODE=five-mb "$VENV/bin/locust" -f "$ROOT/load/locustfile.py" --headless \
      --host "$API_URL" --users 4 --spawn-rate 4 \
      --run-time "${LOAD_FIVE_MB_TIMEOUT:-70}" --stop-timeout 35 || rc=$?
    if [ "$rc" -gt 1 ]; then exit "$rc"; fi
    "$VENV/bin/python" "$ROOT/load/merge_reports.py" || exit 2
    exit 0
    ;;
  *)
    printf 'Usage: %s {api|ui|store-down|load}\n' "$0" >&2
    exit 2
    ;;
esac
