fixed: Normalized escaped quotes in `sub`, correcting both external registration download headers to the plain-quote form required by D29 and D41.
fixed: The S1 location now compares the literal as plain `"literal"`, without literal backslashes, as required by D65 and D140.
fixed: The full-version download header now expects `attachment; filename="Vocab{run}-v1.ttl"` without backslashes, matching D29 and the OpenAPI example.
fixed: The latest-download header now expects `attachment; filename="Vocab{run}.ttl"` without backslashes, matching D29.
Dry-run: exit 0; 8 features, 275 scenarios, 2,084 steps, 0 undefined; all scenarios untested.