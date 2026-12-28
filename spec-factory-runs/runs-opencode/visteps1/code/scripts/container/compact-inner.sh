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
RESP=$(wget -q -O - $A --post-data="" "$BASE/\$/compact/vocabulary") || {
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
      echo "compaction finished"
      exit 0
    fi
    echo "ERROR: compaction task $TID failed: $TASK" >&2
    exit 1
  fi
  i=$((i + 1))
  sleep 2
done
echo "ERROR: compaction task $TID did not finish in time" >&2
exit 1
