#!/usr/bin/env bash
# Prepare one build's tree on this machine before `stack.sh up`:
#  - dangling CA symlinks (they pointed to the old build machine) become copies of this machine's egress CA:
#    names with "bundle" get the full CA bundle, "cacerts" gets the JVM truststore, others the single egress CA;
#  - fuseki/dist (left out of the archive) is the unpacked Apache Jena Fuseki 6.2.0 release (sha256 checked).
set -euo pipefail
W=/root/scan/builds/simpl-open-vocabulary-manager-$1/build/work
BUNDLE=/root/.ccr/ca-bundle.crt
ONE=/root/scan/egress-ca-prod.pem
find "$W" -xtype l \( -name '*.pem' -o -name '*.crt' -o -name 'cacerts' \) -not -path '*/node_modules/*' | while read -r f; do
  rm -f "$f"
  case "$(basename "$f")" in
    *bundle*) cp "$BUNDLE" "$f" ;;
    cacerts) cp /etc/ssl/certs/java/cacerts "$f" ;;
    *) cp "$ONE" "$f" ;;
  esac
  echo "CA placed: ${f#$W/}"
done
if [ "$1" = qwenflash1 ]; then  # README: qwenflash1 copied the build machine's CA to these two paths
  for f in backend/build-ca/egress-ca.pem deploy/certs/egress-ca.pem; do
    mkdir -p "$W/$(dirname $f)"; cp "$ONE" "$W/$f"; echo "CA placed: $f"
  done
fi
if [ "$1" = dsflash2 ]; then cp "$ONE" "$W/build-ca.pem"; echo "CA placed: build-ca.pem"; fi
if [ -f "$W/fuseki/Dockerfile" ] && grep -q 'COPY dist/' "$W/fuseki/Dockerfile" && [ ! -d "$W/fuseki/dist" ]; then
  echo "e3b8b033872cd2f24091603bec1e7eb21cc3e1def5b9572658c48143e86b977f  /root/scan/fuseki-dl/apache-jena-fuseki-6.2.0.tar.gz" | sha256sum -c -
  mkdir -p "$W/fuseki/dist" && tar xzf /root/scan/fuseki-dl/apache-jena-fuseki-6.2.0.tar.gz -C "$W/fuseki/dist" --strip-components=1
  echo "fuseki/dist unpacked (6.2.0)"
fi
# No host networking for containers on this machine (the session's egress proxy listens on the host loopback):
#  - build "network: host" becomes the default bridge network (the egress CA in the build context does the rest);
#  - mistral1 runs every service with network_mode host: they share one network namespace instead (a small "netns"
#    container on the bridge network that publishes 8193, 8196 and 4433 on 127.0.0.1), so localhost between the
#    services still works as on the build machine.
case "$1" in
  glmflash1) sed -i 's/^\(\s*\)network: host$/\1network: default/' "$W/deploy/docker-compose.yml"; echo "build network host -> default" ;;
  mimoflash1) sed -i 's/^\(\s*\)network: host$/\1network: default/' "$W/docker-compose.yml"; echo "build network host -> default" ;;
  mistral1)
    cat > "$W/docker-compose.override.yml" <<'YML'
services:
  netns:
    image: alpine:3.21
    command: ["sleep", "infinity"]
    ports: ["127.0.0.1:8193:8193", "127.0.0.1:8196:8196", "127.0.0.1:4433:80"]  # the UI of this build listens on 80, not 4433
  fuseki: {network_mode: "service:netns"}
  keycloak: {network_mode: "service:netns"}
  backend: {network_mode: "service:netns"}
  backend-store-down: {network_mode: "service:netns"}
  ui: {network_mode: "service:netns"}
YML
    echo "network_mode host -> shared netns container (docker-compose.override.yml)" ;;
esac
# node_modules and the offline Maven repository were left out of the archive; restore them where the build expects them.
case "$1" in
  mimoflash1)  # stack.sh runs `npm run build` on the host and expects node_modules
    [ -d "$W/ui/node_modules" ] || (cd "$W/ui" && npm ci --no-audit --no-fund >/dev/null 2>&1 && echo "ui: npm ci (host)") ;;
  qwengate1)  # stack.sh runs `npm run build:copy`, which copies an existing ui/dist (left out of the archive)
    [ -d "$W/ui/dist" ] || (cd "$W/ui" && npm ci --no-audit --no-fund >/dev/null 2>&1 && npx vite build >/dev/null 2>&1 && echo "ui/dist: vite build (host)") ;;
  mistralvibe1)  # the Dockerfiles copy ui/node_modules (Alpine image) and backend/repository (mvn -o)
    if [ ! -d "$W/ui/node_modules" ]; then
      img=$(sed -n 's/^FROM \(node:[^ ]*\).*/\1/p' "$W/ui/Dockerfile" | head -1)
      docker run --rm -v "$W/ui:/app" -w /app -v /root/scan/egress-cas.pem:/etc/egress-cas.pem:ro \
        -e NODE_EXTRA_CA_CERTS=/etc/egress-cas.pem "$img" npm ci --no-audit --no-fund >/dev/null 2>&1 && echo "ui: npm ci in $img"
    fi
    if [ ! -d "$W/backend/repository" ]; then
      (cd "$W/backend" && mvn -q -B -Dmaven.repo.local="$W/backend/repository" -DskipTests package spring-boot:repackage >/dev/null 2>&1 \
        && rm -rf target && echo "backend/repository filled by a host mvn package")
    fi ;;
esac
