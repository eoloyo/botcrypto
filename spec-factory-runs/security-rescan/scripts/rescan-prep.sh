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
for f in build-ca/egress-ca.pem deploy/certs/egress-ca.pem; do
  [ -d "$W/$(dirname $f)" ] && [ "$1" = qwenflash1 ] && { cp "$ONE" "$W/$f"; echo "CA placed: $f"; }
done
if [ "$1" = dsflash2 ]; then cp "$ONE" "$W/build-ca.pem"; echo "CA placed: build-ca.pem"; fi
if [ -f "$W/fuseki/Dockerfile" ] && grep -q 'COPY dist/' "$W/fuseki/Dockerfile" && [ ! -d "$W/fuseki/dist" ]; then
  echo "e3b8b033872cd2f24091603bec1e7eb21cc3e1def5b9572658c48143e86b977f  /root/scan/fuseki-dl/apache-jena-fuseki-6.2.0.tar.gz" | sha256sum -c -
  mkdir -p "$W/fuseki/dist" && tar xzf /root/scan/fuseki-dl/apache-jena-fuseki-6.2.0.tar.gz -C "$W/fuseki/dist" --strip-components=1
  echo "fuseki/dist unpacked (6.2.0)"
fi
