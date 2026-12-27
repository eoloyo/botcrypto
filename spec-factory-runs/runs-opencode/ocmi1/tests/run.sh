#!/usr/bin/env bash
set -u
ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"
VENV="$ROOT/.venv"
MODE="${1:-}"

if [ ! -x "$VENV/bin/python" ]; then
  python3 -m venv "$VENV"
  "$VENV/bin/pip" install --quiet --disable-pip-version-check -r "$ROOT/requirements.txt"
fi

mkdir -p "$ROOT/reports"

case "$MODE" in
  api)
    rm -f "$ROOT/reports/api.json"
    set +e
    "$VENV/bin/behave" features \
      --tags='not @wip and not @ui and not @store-down' \
      -f json -o "$ROOT/reports/api.json" >"$ROOT/reports/api.log" 2>&1
    rc=$?
    set -e
    if [ -f "$ROOT/reports/api.json" ]; then
      exit 0
    fi
    echo "API run did not produce reports/api.json (exit $rc)" >&2
    cat "$ROOT/reports/api.log" >&2
    exit "$rc"
    ;;
  store-down)
    rm -f "$ROOT/reports/store-down.json"
    set +e
    "$VENV/bin/behave" features \
      --tags='@store-down' \
      -f json -o "$ROOT/reports/store-down.json" >"$ROOT/reports/store-down.log" 2>&1
    rc=$?
    set -e
    if [ -f "$ROOT/reports/store-down.json" ]; then
      exit 0
    fi
    echo "Store-down run did not produce reports/store-down.json (exit $rc)" >&2
    cat "$ROOT/reports/store-down.log" >&2
    exit "$rc"
    ;;
  ui)
    rm -f "$ROOT/reports/ui.json"
    set +e
    "$VENV/bin/behave" features \
      --tags='@ui' \
      -f json -o "$ROOT/reports/ui.json" >"$ROOT/reports/ui.log" 2>&1
    rc=$?
    set -e
    if [ -f "$ROOT/reports/ui.json" ]; then
      exit 0
    fi
    echo "UI run did not produce reports/ui.json (exit $rc)" >&2
    cat "$ROOT/reports/ui.log" >&2
    exit "$rc"
    ;;
  load)
    REPORT="${LOAD_REPORT:-$ROOT/reports/load.json}"
    export LOAD_REPORT="$REPORT"
    export LOAD_SEED="${LOAD_SEED:-true}"
    rm -f "$REPORT"
    set +e
    "$VENV/bin/locust" -f "$ROOT/load/locustfile.py" \
      --headless --only-summary \
      --users "${LOAD_USERS:-21}" --spawn-rate "${LOAD_USERS:-21}" \
      --run-time "${LOAD_DURATION:-300}s" \
      --stop-timeout 10 \
      >"$ROOT/reports/load.log" 2>&1
    rc=$?
    set -e
    if [ -f "$REPORT" ]; then
      exit 0
    fi
    echo "Load run did not produce $REPORT (exit $rc)" >&2
    cat "$ROOT/reports/load.log" >&2
    exit "$rc"
    ;;
  *)
    echo "Usage: ./run.sh api|store-down|load|ui" >&2
    exit 2
    ;;
esac
