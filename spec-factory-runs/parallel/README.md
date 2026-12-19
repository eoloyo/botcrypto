# Parallel writer session (19 Dec 2026)

The main session judges; this session only WRITES three builds of the Vocabulary Manager on Mistral's API in other
harnesses, then hands each build back through the repo. The held-out run-14 suite is not here on purpose: never ask for it.

1. `bash SETUP.sh <kit dir>` (prints SETUP OK).
2. `cd /root/src/spec-factory-runs && setsid nohup python3 /root/bin/mistral-api-monitor.py >/dev/null 2>&1 &`
3. For each run in order ohnano1, fhflash1, fhnano1:
   `cd /root/src/spec-factory-runs && WRITE_ONLY=1 python3 /root/bin/factory-queue.py --only <run> >> queue.log 2>&1`
   (prepares the run, starts the writer through /root/bin/harness-mistralapi, watches it; ends with "<run>: written").
   Never run factory-queue.py with --help (it starts the queue).
4. Pack and push each build when it is written (see the task prompt for the exact commands).
