# Inner script of compact.sh. Runs inside the fuseki container (bash -s).
# Removes status receipts older than one hour (D176) and then runs the Fuseki
# online compaction of the vocabulary dataset (D156, /$/compact with delete old).
# Env: STORE_ADMIN_PASSWORD, GRAPH, CUTOFF (ISO instant, receipts older than
# this are removed).
set -u
A="--user=vm-admin --password=$STORE_ADMIN_PASSWORD"
BASE="http://localhost:3030"

# 1. Receipts older than one hour go, with their links (D176). Two separate
# requests: multi-operation requests with graph-level operations lose triples
# on this Fuseki build (tested), so each statement runs on its own.
UPDATE1="DELETE { GRAPH <$GRAPH> { ?x <http://simpl.eu/vocabulary-manager/ns#statusReceipt> ?rc } }
WHERE { GRAPH <$GRAPH> { ?rc <http://simpl.eu/vocabulary-manager/ns#receiptTime> ?t .
  ?x <http://simpl.eu/vocabulary-manager/ns#statusReceipt> ?rc .
  FILTER(?t < \"$CUTOFF\"^^<http://www.w3.org/2001/XMLSchema#dateTime>) } }"
UPDATE2="DELETE { GRAPH <$GRAPH> { ?rc ?p ?o } }
WHERE { GRAPH <$GRAPH> { ?rc <http://simpl.eu/vocabulary-manager/ns#receiptTime> ?t ; ?p ?o .
  FILTER(?t < \"$CUTOFF\"^^<http://www.w3.org/2001/XMLSchema#dateTime>) } }"
for U in "$UPDATE1" "$UPDATE2"; do
  if ! wget -q -O /dev/null $A --post-data="$U" \
      --header="Content-Type: application/sparql-update" "$BASE/vocabulary/update"; then
    echo "ERROR: receipt cleanup failed" >&2
    exit 1
  fi
done
echo "receipts older than $CUTOFF removed"

# 2. Online compaction (D156). The task runs async; poll it like the backup.
# D156 asks for the compact with "delete old": the Fuseki parameter deleteOld
# defaults to false, so it must be passed explicitly, otherwise every compaction
# keeps a full older copy of the dataset and the volume grows without bound.
# The dataset directory comes from the assembler of the run.
DATA_DIR=$(grep -oE 'tdb2:location[[:space:]]*"[^"]+"' /fuseki-base/configuration/assembler.ttl \
  | head -1 | grep -oE '"[^"]+"' | tr -d '"')
[ -n "$DATA_DIR" ] || DATA_DIR=/fuseki-base/databases/tdb2
generations() { ls -d "$DATA_DIR"/Data-* 2>/dev/null | wc -l; }
apparent_bytes() { du -sb "$DATA_DIR" 2>/dev/null | cut -f1; }

BEFORE_GEN=$(generations)
BEFORE_BYTES=$(apparent_bytes)
echo "store before compaction: $BEFORE_GEN generation(s), $BEFORE_BYTES bytes apparent"

RESP=$(wget -q -O - $A --post-data="" "$BASE/\$/compact/vocabulary?deleteOld=true") || {
  echo "ERROR: could not start the compaction" >&2
  exit 1
}
TID=$(printf '%s' "$RESP" | grep -oE '"taskId" : "[0-9]+"' | grep -oE '[0-9]+')
[ -n "$TID" ] || { echo "ERROR: no task id in: $RESP" >&2; exit 1; }

i=0
while [ "$i" -lt 90 ]; do
  TASK=$(wget -q -O - $A "$BASE/\$/tasks/$TID")
  if printf '%s' "$TASK" | grep -q '"finished"'; then
    if printf '%s' "$TASK" | grep -q '"success" : true'; then
      break
    fi
    echo "ERROR: compaction task $TID failed: $TASK" >&2
    exit 1
  fi
  i=$((i + 1))
  sleep 2
done
if [ "$i" -ge 90 ]; then
  echo "ERROR: compaction task $TID did not finish in time" >&2
  exit 1
fi

# 3. Delete the old generations (D156 "delete old"). The Fuseki parameter
# deleteOld removes only the generation that was current before the compaction,
# so a backlog of older copies (left behind by compactions run without
# deleteOld) would stay forever and the volume would keep growing. TDB2 itself
# treats the Data-* directory with the highest number as the current generation
# (DatabaseOps.findStorageLocation takes the last Data-* directory at startup),
# so the script removes every other generation, the same kind of directories
# Jena deletes itself when deleteOld is set.
current=$(ls -d "$DATA_DIR"/Data-* 2>/dev/null | sort -V | tail -1)
if [ -z "$current" ]; then
  echo "ERROR: no dataset generation found in $DATA_DIR after the compaction" >&2
  exit 1
fi
for d in "$DATA_DIR"/Data-*; do
  [ -d "$d" ] || continue
  if [ "$d" != "$current" ]; then
    echo "removing old generation $d"
    rm -rf "$d"
  fi
done

# 4. Verify the compaction freed the space it should free (D156 "delete old"):
# exactly one generation remains, and the store still answers. When older
# copies are still there, no space was freed and the script must not report
# success.
AFTER_GEN=$(generations)
AFTER_BYTES=$(apparent_bytes)
echo "store after compaction: $AFTER_GEN generation(s), $AFTER_BYTES bytes apparent"
if [ "$AFTER_GEN" -ne 1 ]; then
  echo "ERROR: compaction left $AFTER_GEN generations of the dataset; no space was freed:" >&2
  ls -d "$DATA_DIR"/Data-* >&2
  exit 1
fi
if ! wget -q -O /dev/null $A --post-data="ASK { GRAPH ?g { ?s ?p ?o } }" \
    --header="Content-Type: application/sparql-query" "$BASE/vocabulary/sparql"; then
  echo "ERROR: the store does not answer after the compaction" >&2
  exit 1
fi
echo "compaction finished, old generations removed"
exit 0
