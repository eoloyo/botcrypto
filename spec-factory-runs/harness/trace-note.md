
### Definition of done: traceability, checked by tool
Before you finish, run this and make it print PASS:

    python3 /root/bin/trace-check.py --run-tests --dir {WORK} --input {INPUT}

It runs the build's own tests (backend `mvn test`, the UI's vitest or jest), reads TRACEABILITY.md, and checks every
story and every live decision of the specification. A decision counts only with real evidence:
- confirmed: a file, class, Class.method, function or script named next to it exists AND holds real logic (an empty
  body, a TODO or a "not implemented" stub counts as missing);
- tested: a real test (test annotation and assertions) that names the decision or is named next to it, and that PASSED
  in this test run.
PASS means: every story traced, at least 95% of the decisions confirmed, at least 80% of the decisions backed by a
passing test, at most 2% broken or stub pointers. When it fails, it lists what is missing, stubbed or untested: write the
missing code and tests (not only the trace entries) until it passes. Do not change the checker. The judge runs the same
check, with the same test run, after the build.

### Definition of done: the tests really check each decision's code (mutation testing)
When the traceability check passes, run this once near the end (it takes a few minutes) and make it print PASS:

    python3 /root/bin/decision-mutation.py --dir {WORK} --input {INPUT}

It puts small deliberate bugs (mutants: a changed comparison, a removed call, a different return value) into the Java
code each decision's trace points at, and runs the backend's own unit tests against each one. A test suite that really
checks the code fails on most of them. PASS means: at least 80% of the decisions with Java code behind them have tests
that catch at least 60% of the bugs in that code, and at least 60% of all bugs in decision-linked code are caught. When
it fails, it lists the weak decisions: strengthen their tests (assert exact results, status codes, error bodies and edge
cases), not the trace. Do not change the checker. The judge runs the same check after the build.
