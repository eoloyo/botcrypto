# Inner script of restore.sh. Runs inside the fuseki container (bash -s).
# Restores a backup .nq.gz into the vocabulary dataset following Q3: the backup
# is loaded into a NEW dataset first, the triple count is checked against the
# live dataset, and only then the live graph is replaced, in one atomic update.
# The live data is never touched before the count check has passed, so a failed
# restore never leaves the store emptier than before.
# Env: STORE_ADMIN_PASSWORD, GRAPH, TMP_GRAPH, STAGING, BACKUP_GZ (path of the
# uploaded .nq.gz inside the container).
set -u
A="--user=vm-admin --password=$STORE_ADMIN_PASSWORD"
BASE="http://localhost:3030"
LIVE="$BASE/vocabulary"
STAGE="$BASE/$STAGING"
WORK=/fuseki-base/restore

fail() { echo "RESTORE-ABORT: $*" >&2; exit 1; }

count_graph() { # dataset-base graph-iri -> count on stdout
  wget -q -O - $A --post-data="SELECT (COUNT(*) AS ?c) WHERE { GRAPH <$2> { ?s ?p ?o } }" \
    --header="Content-Type: application/sparql-query" "$1/sparql" \
    | grep -oE '"value": "[0-9]+"' | grep -oE '[0-9]+' | head -1
}

[ -s "$BACKUP_GZ" ] || fail "no backup file at $BACKUP_GZ"
mkdir -p "$WORK"
gunzip -c "$BACKUP_GZ" > "$WORK/backup.nq" || fail "cannot gunzip the backup"
[ -s "$WORK/backup.nq" ] || fail "the backup is empty"
# All component data lives in one named graph. Refuse backups that hold triples
# in any other graph, then strip that graph term so the payload becomes
# n-triples that can be posted into a chosen graph.
TOTAL=$(wc -l < "$WORK/backup.nq")
IN_GRAPH=$(grep -cF " <$GRAPH> ." "$WORK/backup.nq")
if [ "$IN_GRAPH" != "$TOTAL" ]; then
  fail "the backup holds $((TOTAL - IN_GRAPH)) triples outside the component graph; refusing"
fi
sed "s| <$GRAPH> \.$| .|" "$WORK/backup.nq" > "$WORK/backup.nt" || fail "cannot convert the backup"
# Post the payload gzipped: the container wget is slow with a large plain body.
gzip -c "$WORK/backup.nt" > "$WORK/backup.nt.gz" || fail "cannot gzip the payload"
BACKUP_TRIPLES=$(wc -l < "$WORK/backup.nt")
[ "$BACKUP_TRIPLES" -gt 0 ] || fail "the backup holds no triples"

LIVE_BEFORE=$(count_graph "$LIVE" "$GRAPH")
[ -n "$LIVE_BEFORE" ] || fail "cannot count the live dataset"
echo "live triples before: $LIVE_BEFORE, backup triples: $BACKUP_TRIPLES"

# 1. Load the backup into a new dataset (Q3).
wget -q -O /dev/null $A --method=DELETE "$BASE/\$/datasets/$STAGING" 2>/dev/null
sleep 1
if ! wget -q -O /dev/null $A --post-data="dbName=$STAGING&dbType=tdb2" \
    --header="Content-Type: application/x-www-form-urlencoded" "$BASE/\$/datasets"; then
  fail "cannot create the staging dataset"
fi
if ! wget -q -O /dev/null $A --post-file="$BACKUP_GZ" \
    --header="Content-Type: application/n-quads" --header="Content-Encoding: gzip" \
    "$STAGE/data"; then
  fail "cannot load the backup into the staging dataset"
fi
STAGED=$(count_graph "$STAGE" "$GRAPH")
[ -n "$STAGED" ] || fail "cannot count the staging dataset"
echo "staging triples: $STAGED"
if [ "$STAGED" -lt "$LIVE_BEFORE" ]; then
  wget -q -O /dev/null $A --method=DELETE "$BASE/\$/datasets/$STAGING" 2>/dev/null
  fail "the backup holds $STAGED triples, fewer than the live $LIVE_BEFORE; refusing to restore"
fi

# 2. Stage the same data in a temporary graph of the live dataset.
if ! wget -q -O /dev/null $A --post-data="CREATE SILENT GRAPH <$TMP_GRAPH> ; CLEAR SILENT GRAPH <$TMP_GRAPH>" \
    --header="Content-Type: application/sparql-update" "$LIVE/update"; then
  fail "cannot prepare the temporary graph"
fi
if ! wget -q -O /dev/null $A --post-file="$WORK/backup.nt.gz" \
    --header="Content-Type: application/n-triples" --header="Content-Encoding: gzip" \
    "$LIVE/data?graph=$TMP_GRAPH"; then
  fail "cannot load the temporary graph"
fi
STAGED_LIVE=$(count_graph "$LIVE" "$TMP_GRAPH")
if [ "$STAGED_LIVE" != "$STAGED" ]; then
  fail "the temporary graph holds $STAGED_LIVE triples, expected $STAGED; live data untouched"
fi

# 3. Replace the live graph in one atomic update (Q3). A single DELETE/INSERT
# operation: the first UNION branch binds the old triples for the DELETE, the
# second binds the staged triples for the INSERT. Graph-level MOVE, COPY and
# multi-operation CLEAR combos lose triples on this Fuseki build (tested), so
# they are not used.
if ! wget -q -O /dev/null $A \
    --post-data="DELETE { GRAPH <$GRAPH> { ?s ?p ?o } } INSERT { GRAPH <$GRAPH> { ?s2 ?p2 ?o2 } } WHERE { { GRAPH <$GRAPH> { ?s ?p ?o } } UNION { GRAPH <$TMP_GRAPH> { ?s2 ?p2 ?o2 } } }" \
    --header="Content-Type: application/sparql-update" "$LIVE/update"; then
  fail "the atomic replace failed; the staging dataset still holds the backup"
fi
LIVE_AFTER=$(count_graph "$LIVE" "$GRAPH")
if [ "$LIVE_AFTER" != "$STAGED" ]; then
  fail "after the replace the live graph holds $LIVE_AFTER triples, expected $STAGED"
fi

# 4. Remove the staging dataset and the temporary files.
wget -q -O /dev/null $A --method=DELETE "$BASE/\$/datasets/$STAGING" 2>/dev/null
rm -rf "$WORK"
echo "RESTORE-OK: live triples after: $LIVE_AFTER (before: $LIVE_BEFORE)"
