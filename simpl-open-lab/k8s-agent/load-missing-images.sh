#!/usr/bin/env bash
# Harvest every image referenced by pods in the given namespaces (default: all),
# and side-load any that in-cluster containerd can't pull, from the host (which
# trusts the proxy CA). Handles digest-pinned refs via ctr import --digests.
set -u
C=k3s-gvisor
NS_ARGS=()
if [ "$#" -gt 0 ]; then for n in "$@"; do NS_ARGS+=( -n "$n" ); done; FLAGS=("${NS_ARGS[@]}"); SCOPE="$*"; else FLAGS=( -A ); SCOPE="ALL"; fi

echo ">> harvesting image refs from pods ($SCOPE)"
mapfile -t IMAGES < <(docker exec "$C" kubectl get pods "${FLAGS[@]}" \
  -o jsonpath='{range .items[*]}{range .spec.containers[*]}{.image}{"\n"}{end}{range .spec.initContainers[*]}{.image}{"\n"}{end}{end}' 2>/dev/null \
  | sort -u | grep -v '^$')

echo ">> ${#IMAGES[@]} distinct images referenced"
present_digests=$(docker exec "$C" crictl images --digests 2>/dev/null)
loaded=0; skipped=0; failed=0
for img in "${IMAGES[@]}"; do
  # already in cluster by repo:tag?
  base=$(echo "$img" | sed 's/@sha256:.*//')
  if docker exec "$C" crictl images 2>/dev/null | awk '{print $1":"$2}' | grep -qxF "$base"; then
    skipped=$((skipped+1)); continue
  fi
  echo "   pulling $img"
  if ! docker pull "$img" >/dev/null 2>&1; then echo "      HOST PULL FAILED"; failed=$((failed+1)); continue; fi
  if echo "$img" | grep -q '@sha256:'; then
    docker save "$img" 2>/dev/null | docker exec -i "$C" ctr -n k8s.io images import --digests=true - >/dev/null 2>&1 \
      && echo "      imported (digest)" && loaded=$((loaded+1)) || { echo "      IMPORT FAILED"; failed=$((failed+1)); }
  else
    docker save "$img" 2>/dev/null | docker exec -i "$C" ctr -n k8s.io images import - >/dev/null 2>&1 \
      && echo "      imported" && loaded=$((loaded+1)) || { echo "      IMPORT FAILED"; failed=$((failed+1)); }
  fi
done
echo ">> loaded=$loaded skipped(present)=$skipped failed=$failed"
