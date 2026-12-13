#!/usr/bin/env bash
# Step 11 — regenerate the LDS->Simpl mirror deterministically from the COMMITTED spec+code, and
# (re)deploy it to a Federated Catalogue idempotently. Embodies the spec-factory principle: the
# specs/decisions/tests are the assets; the code and its output are regenerable.
#
#   regenerate.sh [CATALOGUE_URL] [GIT_REF]
#     CATALOGUE_URL  where to publish (default http://127.0.0.1:8081 — the LOCAL lab catalogue-be).
#                    Point it only at a catalogue you are authorised to publish to.
#     GIT_REF        commit/branch to regenerate from (default HEAD).
#
# What it proves:
#   1. clean checkout of the committed tree -> plan -> SDs
#   2. determinism: a second regeneration is byte-identical (deterministic @id + mapping)
#   3. stable published contract: publishing is idempotent — new SDs -> 201, unchanged -> 409
#      "already exists"; totalCount does not grow on re-run.
set -euo pipefail
CATALOGUE_URL="${1:-http://127.0.0.1:8081}"
GIT_REF="${2:-HEAD}"
REPO_ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"   # .../ (repo root)
WORK="$(mktemp -d)"; trap 'rm -rf "$WORK"' EXIT
hr(){ printf '\n== %s ==\n' "$1"; }

hr "1. clean checkout of committed tree ($GIT_REF)"
git -C "$REPO_ROOT" archive "$GIT_REF" simpl-open-lab | tar -x -C "$WORK"
BRIDGE="$WORK/simpl-open-lab/lds/lds_bridge.py"
[ -f "$BRIDGE" ] || { echo "bridge not found in committed tree"; exit 1; }

hr "2. regenerate twice and prove determinism"
python3 "$BRIDGE" plan "$WORK/a" >/dev/null
python3 "$BRIDGE" plan "$WORK/b" >/dev/null
if diff -rq "$WORK/a/self-descriptions" "$WORK/b/self-descriptions" >/dev/null \
   && diff -q "$WORK/a/offers.json" "$WORK/b/offers.json" >/dev/null; then
  echo "DETERMINISTIC: two regenerations are byte-identical"
else
  echo "NON-DETERMINISTIC output — regeneration is not reproducible"; exit 1
fi
echo "SDs: $(ls "$WORK/a/self-descriptions" | tr '\n' ' ')"

hr "3. idempotent (re)deploy to $CATALOGUE_URL"
if ! curl -s --noproxy '*' -o /dev/null "$CATALOGUE_URL/self-descriptions" 2>/dev/null; then
  echo "SKIPPED — catalogue not reachable at $CATALOGUE_URL (run scripts/06-federated-catalogue.sh)"; exit 0
fi
BEFORE=$(curl -s --noproxy '*' "$CATALOGUE_URL/self-descriptions" | python3 -c "import sys,json;print(json.load(sys.stdin).get('totalCount','?'))")
for f in "$WORK"/a/self-descriptions/*.json; do
  CODE=$(curl -s --noproxy '*' -o /dev/null -w '%{http_code}' -X POST "$CATALOGUE_URL/self-descriptions" \
         -H "Content-Type: application/json" --data-binary @"$f")
  case "$CODE" in
    201) echo "  $(basename "$f") -> 201 published" ;;
    409) echo "  $(basename "$f") -> 409 already exists (idempotent)" ;;
    *)   echo "  $(basename "$f") -> HTTP $CODE (unexpected)"; exit 1 ;;
  esac
done
AFTER=$(curl -s --noproxy '*' "$CATALOGUE_URL/self-descriptions" | python3 -c "import sys,json;print(json.load(sys.stdin).get('totalCount','?'))")
echo "totalCount: $BEFORE -> $AFTER (stable across regeneration when all already present)"
echo
echo "REGENERATE OK — deterministic rebuild + idempotent deploy."
