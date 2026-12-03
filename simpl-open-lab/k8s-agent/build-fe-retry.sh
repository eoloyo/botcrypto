#!/usr/bin/env bash
# Rebuild one FE image with yarn-install retries (the sandbox egress proxy truncates some npm
# tarballs under load -> "file appears to be corrupt"; yarn install is resumable, so retry heals it).
# Usage: build-fe-retry.sh <project-path> <version>
set -uo pipefail
C=k3s-gvisor; B=/root/simpl-agent-build
path=$1; tag=$2; n=$(basename "$path"); d="$B/src/$n"; img="code.europa.eu:4567/$path:$tag"; L="$B/logs/$n.retry.log"
[ -d "$d" ] || git clone -q --depth 1 --branch "v$tag" "https://code.europa.eu/$path.git" "$d" || { echo "$n clone FAIL"; exit 1; }
cd "$d"
export YARN_REGISTRY=https://registry.npmjs.org
rm -rf node_modules dist
ok=0
for attempt in 1 2 3 4; do
  echo "[$n] yarn install attempt $attempt" | tee -a "$L"
  if yarn install --non-interactive --network-timeout 600000 --network-concurrency 2 >>"$L" 2>&1; then ok=1; break; fi
  echo "[$n] attempt $attempt failed, retrying (cache heals)" | tee -a "$L"
done
[ "$ok" = 1 ] || { echo "$n: yarn install FAILED after retries"; exit 1; }
yarn build >>"$L" 2>&1 || { echo "$n: yarn build FAILED"; exit 1; }
df=Dockerfile
grep -q '^FROM dhi.io/nginx' "$d/Dockerfile" && { sed 's#^FROM dhi.io/nginx:[^ ]*#FROM nginx-fe-base:local#' "$d/Dockerfile" > "$d/Dockerfile.lab"; df=Dockerfile.lab; }
docker build --network host -f "$d/$df" -t "$img" "$d" >>"$L" 2>&1 || { echo "$n: docker build FAILED"; exit 1; }
docker save --platform linux/amd64 "$img" | docker exec -i $C ctr -n k8s.io images import --platform linux/amd64 - >>"$L" 2>&1 || { echo "$n: import FAILED"; exit 1; }
docker rmi "$img" >/dev/null 2>&1
rm -rf "$d/node_modules" "$d/dist"; yarn cache clean >/dev/null 2>&1; docker builder prune -af >/dev/null 2>&1
echo "$n:$tag OK"
