
### Definition of done: traceability, checked by tool
Before you finish, run this and make it print PASS:

    python3 /root/bin/trace-check.py --dir {WORK} --input {INPUT}

It reads TRACEABILITY.md and checks that every story and every live decision of the specification is named, and that
each file, class, Class.method, function or test named next to it really exists in the build. A decision cited in a code
or test comment (for example "// D103: ...") counts too. PASS means: every story traced, at least 95% of the decisions
confirmed, at most 2% broken pointers. When it fails, it lists what is missing or broken: fix TRACEABILITY.md (or the
code, where a decision is not implemented) until it passes. Do not change the checker. The judge runs the same check
after the build.
