#!/usr/bin/env bash
# LDS (EUROPEAN LANGUAGE DATA SPACE) → SIMPL-OPEN CATALOGUE BRIDGE (pilot).
#
# Mirrors LDS offers into Simpl as signed simpl:DataOffering self-descriptions (discovery plane) and
# brokers cross-trust consumption (data plane). Built with the spec-factory process — see
# ../lds/spec/ (frozen input → findings → decisions) and ../lds/tests/ (the acceptance suite).
#
#   LDS side     lds_bridge.py harvests LanguageDCAT-AP offers (a fixture here; a real per-connector
#                DSP CatalogRequest client slots into the Source seam) and maps them to simpl:DataOffering
#   Simpl side   the SDs validate against DataSchema and publish to the Federated Catalogue (06/07)
#   Broker       lds_broker.py is dual-homed: a Simpl consumer negotiates with it in Simpl trust; it
#                re-negotiates in LDS as an LDS member (mock here; real EDC slots into the seam) and
#                relays the EDR/data back
#
# Stand-ins (lab only, DEC-01/02/03/06): a LanguageDCAT-AP FIXTURE (no reachable LDS); a MOCK LDS
# connector for consumption; a template proof instead of the real sd-tooling-be VC-Issuer signature.
# Governance to republish LDS offers under the gateway signature is assumed out of scope (DEC-05/12).
#
# Steps A–C need no Simpl build (fixture + mock). Step D publishes to the lab Federated Catalogue if
# it is already up (06-federated-catalogue.sh); otherwise it is the Step-6 build gate, skipped here.
set -euo pipefail
source "$(dirname "$0")/env.sh"
LDS="$REPO_LAB_DIR/lds"
RUN="$LAB_ROOT/run/lds"; mkdir -p "$RUN"
OUT="$RUN/out"; LOG="$RUN/19.log"; : >"$LOG"
BROKER_PORT="${LDS_BROKER_PORT:-18900}"
CAT_PORT="${CAT_PORT:-8081}"
PY="python3 -I"
BPID=""
cleanup(){ [ -n "$BPID" ] && kill "$BPID" 2>/dev/null || true; }
trap cleanup EXIT
hr(){ printf '\n== %s ==\n' "$1"; }

hr "A. Acceptance suite (the executable definition of done)"
( cd "$LDS" && python3 -m unittest discover -s tests/visible -t . 2>&1 | tail -3 )
( cd "$LDS" && python3 -m unittest discover -s tests/hidden  -t . 2>&1 | tail -3 )

hr "B. Discovery — harvest + map + validate (CORPUS), SDs generated"
$PY "$LDS/lds_bridge.py" plan "$OUT" --types CORPUS
ls "$OUT/self-descriptions"

hr "C. Consumption — broker (mock LDS): discover → negotiate → transfer → relay"
python3 "$LDS/lds_broker.py" --port "$BROKER_PORT" >>"$LOG" 2>&1 & BPID=$!
for _ in $(seq 1 20); do curl -s --noproxy '*' "http://127.0.0.1:$BROKER_PORT/protocol/catalog" >/dev/null 2>&1 && break; sleep 0.5; done
ASSET=$(curl -s --noproxy '*' "http://127.0.0.1:$BROKER_PORT/protocol/catalog" | $PY -c "import sys,json;print(json.load(sys.stdin)['offers'][0]['assetId'])")
echo "  discovered in broker catalog: $ASSET"
NEG=$(curl -s --noproxy '*' -H 'Content-Type: application/json' \
      -d "{\"assetId\":\"$ASSET\",\"consumerId\":\"did:web:consumer.simpl.example\"}" \
      "http://127.0.0.1:$BROKER_PORT/negotiate")
echo "  negotiated: $NEG"
AGR=$(echo "$NEG" | $PY -c "import sys,json;print(json.load(sys.stdin)['simplAgreementId'])")
TRN=$(curl -s --noproxy '*' -H 'Content-Type: application/json' \
      -d "{\"simplAgreementId\":\"$AGR\"}" "http://127.0.0.1:$BROKER_PORT/transfer")
echo "  transferred: $TRN"
echo "$TRN" | $PY -c "import sys,json; d=json.load(sys.stdin); assert d['data'], 'empty relay'; print('  relayed data OK:', d['data'][:60])"
kill "$BPID" 2>/dev/null || true; BPID=""

hr "D. Publish to the Federated Catalogue (real path; needs 06 up on :$CAT_PORT)"
if curl -s --noproxy '*' -o /dev/null -w '%{http_code}' "http://127.0.0.1:$CAT_PORT/self-descriptions" 2>/dev/null | grep -q '^2'; then
  BEFORE=$(curl -s --noproxy '*' "http://127.0.0.1:$CAT_PORT/self-descriptions" | $PY -c "import sys,json;print(json.load(sys.stdin).get('totalCount','?'))")
  $PY "$LDS/lds_bridge.py" publish "$OUT" "http://127.0.0.1:$CAT_PORT"
  AFTER=$(curl -s --noproxy '*' "http://127.0.0.1:$CAT_PORT/self-descriptions" | $PY -c "import sys,json;print(json.load(sys.stdin).get('totalCount','?'))")
  echo "  catalogue totalCount: $BEFORE → $AFTER"
else
  echo "  SKIPPED — Federated Catalogue not up on :$CAT_PORT. Run ./06-federated-catalogue.sh first,"
  echo "  then: python3 $LDS/lds_bridge.py publish $OUT http://127.0.0.1:$CAT_PORT"
  echo "  (this is the Step-6 build gate: SHACL via validation-be + real FC publish — DEC-01.)"
fi

echo
echo "LDS → SIMPL CATALOGUE BRIDGE: pilot steps A–C verified${CAT_PORT:+; D as above}."
