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
