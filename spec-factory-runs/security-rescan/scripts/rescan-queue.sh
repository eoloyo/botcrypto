#!/usr/bin/env bash
# Run rescan-stack.sh for each build in turn; regenerate SUMMARY.md, commit and push the results after every N builds.
# Usage: rescan-queue.sh N RUN [RUN ...]
set -uo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
REPO="$(git -C "$HERE" rev-parse --show-toplevel)"
EVERY=$1; shift
BRANCH=claude/security-rescan-codeql-zap

commit() {
  python3 -I "$HERE/rescan-summary.py" >/dev/null
  cd "$REPO" || return
  git add spec-factory-runs/security-rescan/results spec-factory-runs/security-rescan/scripts
  git diff --cached --quiet && return
  git commit -q -m "security-rescan: stack scans (Schemathesis, ZAP) for $*

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
Claude-Session: https://claude.ai/code/session_01DC1wN2dncoSXmReJyNxhdp"
  for i in 1 2 3 4; do git push -u origin "$BRANCH" && break; sleep $((i * 10)); done
}

done_runs=()
for run in "$@"; do
  bash "$HERE/rescan-stack.sh" "$run"
  done_runs+=("$run")
  if [ ${#done_runs[@]} -ge "$EVERY" ]; then commit "${done_runs[@]}"; done_runs=(); fi
done
[ ${#done_runs[@]} -gt 0 ] && commit "${done_runs[@]}"
echo "QUEUE DONE $(date -u +%H:%M)"
