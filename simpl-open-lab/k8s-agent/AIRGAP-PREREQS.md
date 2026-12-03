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

**Bottom line on the "easy 32 GB laptop install":** it is real, but it leans on
(a) open internet incl. the :4567 registry, (b) a laptop k8s new enough (1.36)
for the MutatingAdmissionPolicy fixes, and (c) ~9 lab workaround scripts that
cap requests, relax probes, tune JVM memory, fix PVCs and reset databases.
Strip any of those — as a hardened/air-gapped/older-k8s deployment would — and
each becomes a manual step. None of this is visible from the one-line
"installed end-to-end on a 32 GB MacBook" claim.
