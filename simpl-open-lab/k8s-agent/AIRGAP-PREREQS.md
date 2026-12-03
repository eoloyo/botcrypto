# Installing prerequisites on the k3s-gVisor sandbox (air-gapped containerd)

Reproducing the ma3u / Buchhorn "Simpl-Open 4.1 on a laptop" install locally
required getting the 4 bootstrap prerequisites running first:
cert-manager, trust-manager, ingress-nginx, argocd. Three non-obvious
blockers, all now solved. Record kept here because `/root` is **not** durable
in this sandbox.

## The environment
- k3s v1.30.6 runs **inside a Docker container** named `k3s-gvisor`
  (containerd 1.7.22, gVisor/runsc pinned to release-20250512.0 for shim API v2).
- The **host** has a working HTTPS forward proxy + CA bundle
  (`/root/.ccr/ca-bundle.crt`), so `docker pull` works for any registry.
- The **in-cluster containerd has neither the proxy env nor the CA**, so it
  cannot pull from quay.io / ghcr.io / registry.k8s.io / public.ecr.aws at all
  (`x509: certificate signed by unknown authority`). Every image must be
  side-loaded from the host.

## Blocker 1 — helm had no kubeconfig
`kubectl` is not installed on the host (we drive it via `docker exec k3s-gvisor
kubectl`). But `helm` IS on the host and ran `helm upgrade --install` against
`localhost:8080` → every release failed instantly, **zero pods created**,
masked as "INSTALL FAILED (see helm status)".

Fix — extract a host-usable kubeconfig (API is published on 127.0.0.1:6443):
```
mkdir -p /root/.kube
docker exec k3s-gvisor cat /etc/rancher/k3s/k3s.yaml > /root/.kube/config
chmod 600 /root/.kube/config          # server line is already 127.0.0.1:6443
export KUBECONFIG=/root/.kube/config  # MUST be exported for every helm call
```

## Blocker 2 — digest-pinned images can't be side-loaded
The ingress-nginx chart pins the controller by **digest**:
`registry.k8s.io/ingress-nginx/controller:v1.15.1@sha256:594ceea...`.
`docker save | ctr import` **rewrites the manifest**, so the registry
manifest-list digest (`sha256:594ceea`) is never present in containerd's
content store. containerd falls back to a network pull → TLS failure.
Re-tagging the imported content to the digest ref does not help (the content
object with that digest genuinely isn't there).

Fix — drop the digest pin so it resolves by **tag** (which we can side-load):
```
helm upgrade --install ingress-nginx ingress-nginx/ingress-nginx -n ingress-nginx \
  --create-namespace \
  --set controller.service.type=ClusterIP \
  --set controller.admissionWebhooks.enabled=false \
  --set controller.image.digest="" \
  --set controller.extraArgs.enable-ssl-passthrough=true \
  --post-renderer /root/simpl-open-lab-work/pr.sh --wait --timeout 4m
```
(For tag-based images the normal pipeline works:
`docker pull X; docker save X | docker exec -i k3s-gvisor ctr -n k8s.io images import -`.)

## Blocker 3 — ArgoCD redis image host is broken in the chart
argo/argo-cd templates `ecr-public.aws.com/docker/library/redis:8.6.4-alpine`
— `ecr-public.aws.com` is not a real host (the real one is `public.ecr.aws`).
Fix — pull the real image from Docker Hub and retag to the exact broken name:
```
docker pull redis:8.6.4-alpine
docker tag  redis:8.6.4-alpine ecr-public.aws.com/docker/library/redis:8.6.4-alpine
docker save ecr-public.aws.com/docker/library/redis:8.6.4-alpine \
  | docker exec -i k3s-gvisor ctr -n k8s.io images import -
```
Also side-load `ghcr.io/dexidp/dex:v2.46.1` and `quay.io/argoproj/argocd:v3.6.4`.

## General note / cleaner alternative
The robust fix for all of the above is to give the **in-cluster containerd**
the proxy env + CA (recreate the k3s container with `-e HTTPS_PROXY=... -e
HTTP_PROXY=...` and the CA mounted into its trust store, or a k3s
`registries.yaml`). Then every pull — tag or digest — works natively and none
of the side-loading / digest surgery is needed. We used side-loading here to
avoid tearing down the running cluster mid-install.

The post-renderer `pr.sh` (-> inject-runsc.py) stamps `runtimeClassName: runsc`
and `imagePullPolicy: IfNotPresent` on every workload, which is what lets the
side-loaded images be used without a registry round-trip.

## Blocker 4 — the post-renderer can't reach helm hooks or system pods
runc **cannot create any pod sandbox** in this nested environment, so every pod
needs `runtimeClassName: runsc`. The post-renderer only stamps the workloads it
renders — it does **not** touch:
- k3s's own system pods (coredns, local-path-provisioner) → they sat `Pending`;
- helm **pre-install hook Jobs** (e.g. `argocd-redis-secret-init`) → created
  with runc → `FailedCreatePodSandBox: runc create failed: can't get final
  child's PID from pipe: EOF`, which **blocks the whole argocd install** behind
  the hook.

Fix — make **runsc the default runtime** in containerd so nothing depends on
the per-workload stamp. The base k3s template emits
`[plugins."io.containerd.grpc.v1.cri".containerd]` **without**
`default_runtime_name`, and you can't re-declare that table in the `.tmpl`
(TOML "duplicated tables"). So instead of templating, make the `.tmpl` the
full **rendered** config with the key added (it has no `{{ }}` directives, so
k3s reproduces it verbatim):
```
# in the running container, add the key to the rendered config:
sed -i 's|^\[plugins."io.containerd.grpc.v1.cri".containerd\]|&\n  default_runtime_name = "runsc"|' \
  /var/lib/rancher/k3s/agent/etc/containerd/config.toml
# copy that rendered file out to the host-mounted tmpl, then restart:
docker cp k3s-gvisor:/var/lib/rancher/k3s/agent/etc/containerd/config.toml \
  simpl-open-lab/k8s-gvisor/config/config.toml.tmpl
docker restart k3s-gvisor
```
The old templated version is kept as `config.toml.tmpl.templated.bak`. After
this, coredns/local-path and all helm hooks run under gVisor with no stamping
needed (the post-renderer is still useful for `imagePullPolicy: IfNotPresent`).

---

# Part 2 — deploying Common Components (the ma3u app-of-apps) offline

`common_components:4.1.1` is a 4 KB **app-of-apps**: it only emits ArgoCD
Application CRs (openbao, vswh, main) that in turn pull ~10 helm charts + a git
repo and ~25 images from code.europa.eu, openbao.github.io, ghcr.io, quay.io,
zalando, elastic, Docker Hub. To run it offline we had to:

## argocd-repo-server needs the proxy CA
Pods get **direct** TCP egress, but a transparent MITM proxy terminates all
443 and only the host trusts its CA — so repo-server's `helm pull` / `git`
fail `x509: unknown authority`. Fix: configmap of `/root/.ccr/ca-bundle.crt`
mounted into repo-server with `SSL_CERT_FILE` + `GIT_SSL_CAINFO` pointing at
it. (One CA suffices because the proxy fronts every host.)

## The Application has no auto-sync
ma3u's `10-common.yaml` has no `syncPolicy`. Patch in
`syncPolicy.automated{prune,selfHeal}` + `CreateNamespace=true` or it sits
`OutOfSync`.

## Blocker 5 — images on a non-standard registry port are unreachable
`job-tools:1.0.0` lives on `code.europa.eu:4567` (GitLab container registry).
The agent proxy **does not support non-443 HTTPS ports** (by design), so it
can't be pulled at all. It's used in one openbao-config init container that
only needs `openssl`+`kubectl`, so we built a drop-in substitute
(`job-tools-sub/Dockerfile`: `alpine/kubectl` + `apk add openssl bash jq curl`)
and imported it under the exact name. **Finding:** a real hardened/air-gapped
Simpl deploy must mirror the :4567 GitLab registry; it is not reachable over
standard 443 egress.

## Blocker 6 — Docker Hub anonymous rate limits (HTTP 429)
busybox / curlimages/curl / nginx hit `429 Too Many Requests`. Pull the same
images from a 443 mirror (quay.io, public.ecr.aws) and retag to the Hub name.

## Blocker 7 — ReadWriteMany PVCs never bind (no RWX provisioner)
`init-bao-common-pvc` (and `apprise-...-state`) request **RWX**; local-path is
RWO-only, so they stay `Pending` → openbao-init never runs → OpenBao stays
`security barrier not initialized` → the whole secret chain stalls. ma3u's
fix 11 recreates them on an `nfs` class; with no NFS we recreate them
**RWO/local-path** (fine on a single node, where RWO allows multiple same-node
pods). local-path is `WaitForFirstConsumer`, so they bind when the init pod
schedules.

## Blocker 8 — ma3u's lab fixes all require Kubernetes 1.36
`03-trust.yaml` (local-CA trust injection), `12-cap-requests.yaml` (cap mem/cpu
requests), `20-single-node-affinity.yaml` (drop openbao-injector anti-affinity)
are all `MutatingAdmissionPolicy` (admissionregistration.k8s.io/v1) — **GA only
in k8s 1.36**. This cluster is k3s 1.30, so none apply. They must be
re-expressed as a mutating webhook (Kyverno) or by direct patching with
selfHeal disabled. The single-node anti-affinity issue is benign (a 1/2
"Degraded" injector still serves); request-capping and trust-injection need
translation before the Authority backends (which do mutual HTTPS over
`*.simpl.test`) will come up.

## Blocker 9 — the egress proxy MITMs *in-cluster* pod→ingress HTTPS
The real keystone. openbao-config step `4-common-secrets` runs `bao` against
`https://secrets.common.simpl.test` and failed `x509: unknown authority` even
after the simpl-trust bundle (with simpl-ca) was injected. Reason: the
sandbox's transparent egress proxy intercepts the pod's TLS to that name and
presents its **own** cert (`issuer=O=Anthropic, CN=Egress Gateway SDS Issuing
CA`), not the simpl-ca ingress cert. Two fixes together:
1. **Trust the proxy CA inside the cluster** — ma3u's `03-trust.yaml` already
   anticipated this with a `corporate-ca` source ("only needed behind
   TLS-inspecting proxies, e.g. corporate SASE"), which we'd dropped. Recreate
   it from `/root/.ccr/ca-bundle.crt` as secret `corporate-ca` in cert-manager
   and add it as a Bundle source. After this the x509 error becomes
   `403 Destination IP is in a private/reserved range` — progress: TLS now
   verifies, but the proxy refuses the connection because…
2. **Keep the traffic in-cluster** — `*.simpl.test` resolved to the fake
   LoadBalancer IP `192.168.97.200`, which isn't a ClusterIP, so the packet
   left the node and hit the egress proxy (which blocks private IPs). Repoint
   coredns's `simpl.test` template at the **ingress-nginx ClusterIP** so the
   traffic is handled in-cluster by kube-proxy and never reaches the egress
   proxy. After both, `bao` reaches OpenBao (TLS verified; only auth remained)
   and openbao-config runs to completion.

This is a pure **sandbox artifact** (an egress proxy that MITMs and filters
even node-internal 443). On a normal laptop/cluster, pod→ingress stays internal
and sees the real simpl-ca cert, so neither fix is needed — another thing the
"it just worked on my MacBook" claim never has to confront.

## Kyverno translation of ma3u's 1.36 policies
`kyverno-simpl-trust.yaml` (in this dir) is the k8s-1.30 replacement for
`03-trust.yaml`: a Kyverno ClusterPolicy that mounts the `simpl-trust` bundle
and sets SSL_CERT_FILE / REQUESTS_CA_BUNDLE / NODE_EXTRA_CA_CERTS /
GIT_SSL_CAINFO / BAO_CACERT / VAULT_CACERT / JAVA_TOOL_OPTIONS on every
container and initContainer in the simpl namespaces. Install Kyverno
admission-controller-only (`backgroundController/cleanupController/
reportsController/webhooksCleanup/policyReportsCleanup` all disabled) to keep
the node light. **Critical gotcha:** set
`pod-policies.kyverno.io/autogen-controllers: none` on the policy — otherwise
Kyverno autogen also mutates Job/Deployment pod templates, and re-mutating an
**immutable Job template** on every update wedges the resource (can't even
clear a finalizer) and breaks argocd's server-side diff.

## ArgoCD friction worth knowing
- The chart sets `ServerSideApply=true` on the `common` app, which forces
  server-side **diff**; a server-side-apply dry-run on an immutable Job
  (apprise-loader) or a changed-immutable PVC throws a ComparisonError that
  wedges the whole app. Disable it: `controller.diff.server.side=false` in
  argocd-cmd-params-cm + restart the application-controller, and strip
  `ServerSideApply` from the app's syncOptions (disable common-deployer
  selfHeal first, or it restores it).
- A single OutOfSync immutable PVC fails the whole sync (so PostSync hooks like
  openbao-config never run). Add it to the app's `ignoreDifferences`
  (`jqPathExpressions: [".spec"]`) so the sync succeeds and the hooks fire.

## Blocker 10 — every image is `imagePullPolicy: Always` (air-gap deadlock)

Effectively every container and initContainer in the Simpl charts sets
`imagePullPolicy: Always`. Side-loading images into the node's containerd
(`docker save | ctr -n k8s.io images import -`) is not enough: with `Always`,
kubelet does a registry HEAD against `code.europa.eu:4567` on **every** pod
start, which is unreachable offline → `ErrImagePull` → `ImagePullBackOff`, and
the locally-present image is never used. Symptom is confusing because
`ctr images ls` shows the image right there while the pod reports it can't pull.
Fix (kyverno-image-pullpolicy.yaml): a Kyverno ClusterPolicy that rewrites
`imagePullPolicy: IfNotPresent` on all containers/initContainers in the simpl
namespaces, so imported images are used as-is. (`autogen-controllers=none`, same
reason as the trust policy — immutable Job templates must not be autogen-mutated.)
Then delete the stuck pods once so their replacements are mutated.

## Blocker 11 — curl initContainers ignore `SSL_CERT_FILE`

keycloak's `init-spi` (and other `curlimages/curl` initContainers) download SPI
jars over HTTPS, which the egress proxy MITMs. Injecting `SSL_CERT_FILE` (as the
trust policy did for OpenSSL/Python/Node) is *not* enough for curl: the
`curlimages/curl` binary is built with a compiled-in CA path
(`--with-ca-bundle=...`), and curl only falls back to OpenSSL's `SSL_CERT_FILE`
when no build-time bundle is set. So curl kept failing with "self-signed
certificate in certificate chain" against the proxy CA despite `SSL_CERT_FILE`
being present. Fix: add `CURL_CA_BUNDLE=/etc/simpl-trust/ca-bundle.crt` to the
trust-injection env (kyverno-simpl-trust.yaml) — curl always honors that one.
After recreating keycloak-0, `init-spi` completed and the pod reached Running.

## Blocker 12 — kubelet image GC deletes side-loaded images

In this nested-overlay setup cadvisor miscomputes imagefs, and kubelet's image
garbage collector fires ("attempted to free 15 GB, found 40 MB eligible"),
deleting every imported image **not currently referenced by a running pod** —
which is exactly the freshly-built ones whose pods are still stuck pulling
(see Blocker 10). A whole build cycle of 14 images can vanish. Because image GC
only spares in-use images and the pods can't start until the images exist, it is
a deadlock. Fix: disable image GC by setting a 100% high threshold. k3s reads
`/etc/rancher/k3s/config.yaml` at startup and *merges* `kubelet-arg` list values
with the container's CLI args, so inside the k3s container:

```yaml
# /etc/rancher/k3s/config.yaml
kubelet-arg:
  - "image-gc-high-threshold=100"
  - "image-gc-low-threshold=99"
```

then `docker restart k3s-gvisor`. Verify it took effect via the live kubelet
config (`kubectl get --raw /api/v1/nodes/<node>/proxy/configz` →
`imageGCHighThresholdPercent: 100`), not `/proc/1/cmdline` (config.yaml args are
parsed internally, not re-exec'd, so they don't appear there).

## Blocker 13 — Redis (Lettuce) 500 ms init timeout vs gVisor cold-start handshake

`authentication-provider-be` and `users-roles-be` crash-loop at
`redisKeyValueAdapter` start with
`RedisConnectionException: Unable to connect to redis-master.authority.svc.cluster.local/<unresolved>:6379`
→ `RedisCommandTimeoutException: Connection initialization timed out after 500
millisecond(s)`. The image hard-codes a 500 ms Lettuce connection-init timeout.
`redis-cli` to the same Service succeeds (PONG), so the server, password
(`redis-secrets#redis`) and ACL are fine — the failure is purely that a cold JVM
under gVisor takes longer than 500 ms to do DNS + TCP + AUTH + HELLO on the very
first connection (note the `<unresolved>` host). Fix without rebuilding: point
the client at the Service **ClusterIP** so the handshake carries no DNS leg, and
raise the Spring timeouts:

```
kubectl set env deploy/<be> -n authority \
  SPRING_DATA_REDIS_HOST=<redis-master ClusterIP> \
  SPRING_DATA_REDIS_TIMEOUT=15s SPRING_DATA_REDIS_CONNECT_TIMEOUT=15s
```

The env var overrides the chart's `spring.data.redis.host` (a DNS name) and the
yaml `password: admin` placeholder. "Easy install" on bare Docker Desktop never
hits this because the handshake there is sub-millisecond.

## Blocker 14 — in-cluster `*.simpl.test` ingress FQDNs do not resolve

`users-roles-be`'s liquibase bootstrap calls Keycloak through the **public
ingress hostname** `https://authority.be.authority.simpl.test` and dies with
`UnknownHostException: Name does not resolve`. The charts assume every component
reaches every other one via the ingress FQDN, which on a laptop resolves through
the host's `/etc/hosts`/dnsmasq — but **pods** use CoreDNS, which knows nothing
about `simpl.test`. Fix: add a CoreDNS zone that maps the ingress FQDNs to the
ingress-controller ClusterIP (k3s imports `/etc/coredns/custom/*.server`):

```yaml
# configmap coredns-custom -n kube-system, key simpl.server
simpl.test:53 {
    hosts {
        <ingress-nginx ClusterIP> authority.be.authority.simpl.test authority.fe.authority.simpl.test \
            kafka-bootstrap.common.simpl.test kafka0.common.simpl.test \
            mailpit.common.simpl.test secrets.common.simpl.test
        fallthrough
    }
    forward . /etc/resolv.conf
}
```

then `kubectl rollout restart deploy/coredns -n kube-system`.

## Blocker 15 — trust-store injection is inconsistent across workloads → PKIX

With Blocker 14 fixed, `users-roles-be` then fails the same Keycloak call with
`PKIX path building failed: unable to find valid certification path` even though
the ingress cert is signed by the in-cluster `Simpl-Open Local Root CA` and that
root **is** present in the mounted `simpl-trust` bundle (both `ca-bundle.crt` and
`truststore.jks`, 162 entries). Root cause: the JVM never looks at that
truststore — this pod's effective `JAVA_TOOL_OPTIONS` was only
`-XX:-UseBASE64Intrinsics` (a gVisor workaround), i.e. the trust-manager /
admission injection that set `-Djavax.net.ssl.trustStore=...` landed on some
backends (e.g. `authentication-provider-be`) but **not** this one, so it fell
back to the stock JDK `cacerts` (public CAs only). This is the admission-webhook
unreliability of Blocker 9/the nested env showing up as a *partial* mutation.
Fix per-workload:

```
kubectl set env deploy/users-roles-be -n authority \
  JAVA_TOOL_OPTIONS='-XX:-UseBASE64Intrinsics -Djavax.net.ssl.trustStore=/etc/simpl-trust/truststore.jks -Djavax.net.ssl.trustStorePassword=changeit'
```

(the `simpl-trust` volume is already mounted; only the JVM flag was missing).

## Blocker 16 — EJBCA / WildFly auto-sizes `-Xmx` to ~95 % of node RAM → OOM

The EJBCA pod ships **no** resource requests/limits, and its `start.sh` computes
the heap from total machine memory (`/proc/meminfo`), so on the lab node it chose
`-Xmx15751m` on a 16 GB node — the JVM alone exceeds node RAM and is OOM-killed
(`Killed`, exit 137) before `ejbca.ear` deploys, taking `identity-provider-be`
(which mounts the yet-to-be-created `ejbca-rest-api-secret`) down with it. The
script skips its auto-sizing entirely when `JAVA_OPTS_CUSTOM` is already set, so:

```
kubectl set env deploy/ejbca-community-helm -n authority --containers='*' \
  JAVA_OPTS_CUSTOM='-Xms128m -Xmx2560m -Xss256k -XX:MetaspaceSize=160m -XX:MaxMetaspaceSize=256m -XX:+UseParallelGC -XX:+ExitOnOutOfMemoryError -Djava.net.preferIPv4Stack=true'
```

(set it on **both** the `ejbca-init` and main container — the init container runs
the same WildFly to bootstrap the CAs).

## Blocker 17 — CPU oversubscription aborts WildFly boot (`TimeoutException`)

Even with the heap capped, EJBCA's WildFly boot rolled back with
`WFLYCTL0190 ... java.util.concurrent.TimeoutException` on `add-deployer-chains`
/ `boottime-controller-initializer-step`, then the JVM was killed. Cause is not
memory (7 GB free) but **CPU**: with keycloak + 6 Spring-Boot JVMs + EJBCA all
booting on a 4-vCPU node under gVisor, `loadavg` sat at **20–50** and WildFly's
default 300 s boot-step timeout expired. Fix: give boot steps headroom and cut
concurrent load:

```
# add to JAVA_OPTS_CUSTOM:
-Djboss.as.management.blocking.timeout=1800 -Dorg.jboss.as.server.bootstrap.timeout=1800
# and temporarily scale down the non-PKI common stack while EJBCA bootstraps:
kubectl scale -n common deploy/strimzi-cluster-operator deploy/apprise-notification-apprise \
  deploy/kafka-entity-operator --replicas=0
```

EJBCA then reaches `ejbca.ear.deployed` → `super admin ready` → runs its CA /
REST bootstrap. This is the clearest refutation of "runs on a laptop": the
bottleneck is **cores**, not the 32 GB of RAM the claim advertises.

## Blocker 18 — Authority self-onboarding dead-ends at credential activation

With every pod Ready, the Authority still isn't usable until it onboards
*itself*: the `initialization-authority` Job drives the tier-1 API to mint the
Authority's own participant credential, and `tier2-proxy` refuses to start until
`GET /tier1/v2/credentials/active` returns 200. Observing that Job end-to-end
surfaced the real onboarding flow and its failure:

```
POST authn  /tier1/v2/keypairs                      201  (generate keypair)
PUT  authn  /tier1/v2/identity/dataspace            200
POST authn  /tier1/v2/keypairs/{id}/csr             200  (CSR)
POST idp    /tier1/v2/participants                   201  (create participant)
PUT  idp    /tier1/v2/participants/{id}/csr          201
POST idp    /tier1/v2/participants/{id}/credentials  200  (EJBCA issues cert, status VALID)
POST authn  /tier1/v2/credentials                    400  <-- "credential is not valid, status is UNKNOWN"
```

EJBCA issues a perfectly valid cert chain (`OnBoardingCA`→`SimplCA`), but the
final *activation* on authn-provider rejects it. Root cause in the authn-provider
log: credential validation finds the trusted/trustor-authority lists empty and
falls back to fetching the issuing CA cert over HTTPS —
`Error retrieving certificate from https://authority.be.authority.simpl.test/ca/OnBoardingCA
(certificate_unknown) PKIX path building failed`. That is **Blocker 15 again**:
authn-provider's JVM had only `-XX:-UseBASE64Intrinsics`, no
`-Djavax.net.ssl.trustStore`, so its outbound TLS to the ingress didn't trust the
Simpl root. Applying the truststore flag to `authentication-provider-be` and
re-running the Job makes every step return 2xx, `credentials/active` flip to 200,
and `tier2-proxy`/`tier2-gateway` start — **a fully onboarded Authority (17/17
Ready)**.

Two aggravating traps while recovering this:
- **Not idempotent / split state.** State lives in two DBs (authn `keypair`/
  `credential`, idp `participant`/`credential`). A partial failure leaves a
  keypair/participant behind; retries then hit `409 Unique constraint
  keypair_v2_name_key` or `409 Authority already initialized`, and there is **no
  participant DELETE API** (`405`), so recovery needs direct SQL on
  `authority_authenticationprovider` (delete `private_key`→`keypair`) and
  `authority_identityprovider` (delete `credential`→`participant`).
- **ArgoCD recreates the hook Job on every sync**, so 4 copies ran concurrently
  and raced on the unique keypair name. Suspend duplicates
  (`kubectl patch job … -p '{"spec":{"suspend":true}}'`) and run exactly one.

**Bottom line on the "easy 32 GB laptop install":** it is real, but it leans on
(a) open internet incl. the :4567 registry, (b) a laptop k8s new enough (1.36)
for the MutatingAdmissionPolicy fixes, (c) host-level `*.simpl.test` DNS and
sub-ms localhost networking (Blockers 13–14), (d) admission webhooks that
actually fire so trust/secret/JVM mutations are applied uniformly (Blocker 15),
and (e) spare CPU — the full stack wants far more than 4 cores to boot the JVMs
concurrently (Blockers 16–17), plus (f) a credential-activation path whose TLS
trust and idempotency happen to work on the laptop (Blocker 18), plus ~9 lab
workaround scripts that cap requests, relax probes, tune JVM memory, fix PVCs and
reset databases. Strip any of those — as a hardened/air-gapped/older-k8s/
constrained-CPU deployment would — and each becomes a manual step. None of this
is visible from the one-line "installed end-to-end on a 32 GB MacBook" claim.

**Outcome in this sandbox:** after working through Blockers 1–18 the full
Common + Authority stack reached **17/17 Ready**, the Authority completed its
self-onboarding (`credentials/active` = 200, a VALID credential issued by the
local `OnBoardingCA`/`SimplCA` chain, valid to 2028), and the tier-2
participant-facing proxy/gateway came up — i.e. the "easy install" is reproducible
on a hardened k3s-gVisor host, but only after ~18 distinct manual interventions
that the one-line claim hides.
