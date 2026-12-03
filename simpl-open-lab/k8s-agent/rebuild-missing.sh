#!/usr/bin/env bash
# Rebuild + import the Simpl images the kubelet image-GC deleted (GC now disabled). Sequential to
# avoid proxy 429 / shared-yarn-cache corruption seen with concurrent builds. Backends (Maven,
# reliable) first since they are the onboarding critical path; then ejbca; then the 3 FE with retries.
set -uo pipefail
B=/root/simpl-agent-build; cd "$B"
R="$B/rebuild-missing.log"; : > "$R"
log(){ echo "[$(date +%H:%M:%S)] $*" | tee -a "$R"; }

BES="authentication-provider-be identity-provider-be onboarding-be security-attributes-provider-be users-roles-be tier-1-gateway tier-2-gateway tier-2-proxy"
log "=== BACKENDS (Maven) ==="
for n in $BES; do
  log "--- build $n ---"
  bash "$B/build-images.sh" "$n" >>"$R" 2>&1 && log "$n OK" || log "$n FAILED"
done

log "=== EJBCA preconfig ==="
bash "$B/build-images.sh" ejbca-preconfig >>"$R" 2>&1 && log "ejbca-preconfig OK" || log "ejbca-preconfig FAILED"

log "=== FRONTENDS (yarn, with retries) ==="
P=simpl/simpl-open/security/access-control-and-trust
bash "$B/build-fe-retry.sh" "$P/identity-provider-federation/identity-provider/identity-provider-fe" 3.0.8 >>"$R" 2>&1 && log "identity-provider-fe OK" || log "identity-provider-fe FAILED"
bash "$B/build-fe-retry.sh" "$P/authentication-provider-federation/authentication-provider/authentication-provider-fe" 3.0.5 >>"$R" 2>&1 && log "authentication-provider-fe OK" || log "authentication-provider-fe FAILED"
bash "$B/build-fe-retry.sh" "$P/security-attribute-provider-federation/security-attributes-provider/security-attribute-provider-fe" 3.0.2 >>"$R" 2>&1 && log "security-attribute-provider-fe OK" || log "security-attribute-provider-fe FAILED"

log "=== ALL DONE ==="
docker exec k3s-gvisor ctr -n k8s.io images ls 2>/dev/null | grep -iE "\-be:|\-fe:|gateway|proxy|ejbca-preconfig" | awk '{print $1}' | sed 's#.*/##' | sort -u | tee -a "$R"
