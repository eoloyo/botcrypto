#!/usr/bin/env bash
set -uo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
MODE="${1:-api}"
VENV="$ROOT/.venv"

if [ ! -x "$VENV/bin/python" ]; then
  python3 -m venv "$VENV" || exit 1
fi
if [ ! -f "$VENV/.requirements-installed" ]; then
  "$VENV/bin/pip" install -r "$ROOT/requirements.txt" || exit 1
  touch "$VENV/.requirements-installed"
fi

mkdir -p "$ROOT/reports"
export API_URL="${API_URL:-http://localhost:8196/v1}"
export TOKEN_URL="${TOKEN_URL:-http://localhost:8193/realms/simpl/protocol/openid-connect/token}"
export TOKEN_URL_OTHER="${TOKEN_URL_OTHER:-http://localhost:8193/realms/simpl-other/protocol/openid-connect/token}"
export TOKEN_CLIENT="${TOKEN_CLIENT:-vocabulary-tests}"
export TOKEN_CLIENT_NOAUD="${TOKEN_CLIENT_NOAUD:-vocabulary-tests-noaud}"
export TOKEN_CLIENT_SHORT="${TOKEN_CLIENT_SHORT:-vocabulary-tests-short}"
export ADMIN_USERNAME="${ADMIN_USERNAME:-ga-admin}"
export VIEWER_USERNAME="${VIEWER_USERNAME:-ga-viewer}"
export NOROLE_USERNAME="${NOROLE_USERNAME:-ga-norole}"
export TEST_PASSWORD="${TEST_PASSWORD:-Password1!}"
export VOCABULARY_CONTENT_BASE_URL="${VOCABULARY_CONTENT_BASE_URL:-https://authority.example/vocabulary-manager}"
export UI_URL="${UI_URL:-http://localhost:4433}"
export STORE_DOWN_API_URL="${STORE_DOWN_API_URL:-http://localhost:8199/v1}"

case "$MODE" in
  api)
    REPORT="$ROOT/reports/api.json"
    rm -f "$REPORT"
    "$VENV/bin/behave" --tags='~@wip' --tags='~@ui' --tags='~@store-down' --format json --outfile "$REPORT" "$ROOT/features"
    STATUS=$?
    ;;
  ui)
    if [ ! -f "$ROOT/node_modules/axe-core/axe.min.js" ]; then
      if command -v npm >/dev/null 2>&1; then
        NPM="$(command -v npm)"
      elif [ -x /opt/node22/bin/npm ]; then
        NPM=/opt/node22/bin/npm
      else
        printf 'npm is required for axe-core\n' >&2
        exit 1
      fi
      "$NPM" install --prefix "$ROOT" --no-audit --no-fund || exit 1
    fi
    REPORT="$ROOT/reports/ui.json"
    rm -f "$REPORT"
    "$VENV/bin/behave" --tags='@ui' --tags='~@wip' --tags='~@manual' --format json --outfile "$REPORT" "$ROOT/features"
    STATUS=$?
    ;;
  store-down)
    export API_URL="$STORE_DOWN_API_URL"
    REPORT="$ROOT/reports/store-down.json"
    rm -f "$REPORT"
    "$VENV/bin/behave" --tags='@store-down' --tags='~@wip' --format json --outfile "$REPORT" "$ROOT/features"
    STATUS=$?
    ;;
  load)
    "$VENV/bin/python" "$ROOT/load/run_load.py"
    STATUS=$?
    exit "$STATUS"
    ;;
  dry-run)
    "$VENV/bin/behave" --dry-run "$ROOT/features"
    exit $?
    ;;
  *)
    printf 'Usage: %s {api|ui|store-down|load|dry-run}\n' "$0" >&2
    exit 2
    ;;
esac

"$VENV/bin/python" -c 'import json,sys; data=json.load(open(sys.argv[1])); assert isinstance(data,list) and any(feature.get("elements") for feature in data)' "$REPORT"
VALID=$?
if [ "$VALID" -ne 0 ]; then
  exit "$VALID"
fi
if [ "$STATUS" -gt 1 ]; then
  exit "$STATUS"
fi
exit 0
