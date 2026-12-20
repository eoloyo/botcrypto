

### When you are done: stop
This run ends only when you end your turn. Nobody will tell you to stop, and every extra step costs time and money.
Your work is DONE as soon as all of these hold, checked in this order:
1. `stack.sh` starts the complete stack and `smoke.sh` (or your equivalent end-to-end check) exits 0;
2. the build's own tests pass;
3. the traceability command above prints PASS.

Before the final check, run `docker compose -p vm-factory-run14 down -v --remove-orphans`, then `bash stack.sh up` and
`bash smoke.sh`, so the stack is proven from empty volumes the way the judge starts it.

The moment the traceability command prints PASS after 1 and 2: stop working. Do not start another audit, review or
polish round, do not look for further improvements, do not run the check again "to be sure". Reply with a short final
summary (what was built, the PASS line, known gaps) and make NO further tool call: that reply ends the run.
If it prints FAIL, fix only what it lists, then run it again. Never rewrite TRACEABILITY.md or tests that already count.

### One worker per file
Do the work yourself, one step after the other. If your tools let you start helpers or sub-agents: start at most one at
a time, give it a list of files it alone owns, wait for it to finish, and check its result before the next step. Never
run two workers that can edit the same files (tests, TRACEABILITY.md, pom.xml, package.json, compose files) at the same
time. Never send an "audit" helper to look for more problems after the check has passed.
