#!/usr/bin/env bash
set -uo pipefail
B=/root/simpl-agent-build; R="$B/fe-rebuild-base.log"; : > "$R"
log(){ echo "[$(date +%H:%M:%S)] $*" | tee -a "$R"; }
P=simpl/simpl-open
declare -A FE=(
  ["$P/governance/participant-management/onboarding/onboarding/onboarding-fe"]=3.0.5
  ["$P/governance/participant-management/user-roles/user-roles/users-roles-fe"]=3.0.4
  ["$P/security/access-control-and-trust/identity-provider-federation/identity-provider/identity-provider-fe"]=3.0.8
  ["$P/security/access-control-and-trust/authentication-provider-federation/authentication-provider/authentication-provider-fe"]=3.0.5
  ["$P/security/access-control-and-trust/security-attribute-provider-federation/security-attributes-provider/security-attribute-provider-fe"]=3.0.2
)
for path in "${!FE[@]}"; do
  tag=${FE[$path]}; n=$(basename "$path")
  log "--- rebuild $n:$tag ---"
  bash "$B/build-fe-retry.sh" "$path" "$tag" >>"$R" 2>&1 && log "$n OK" || log "$n FAILED"
done
log "=== FE REBUILD DONE ==="
