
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
