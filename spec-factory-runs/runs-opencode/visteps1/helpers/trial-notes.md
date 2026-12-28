### Sandbox notes (about this machine, not the specification)
1. Outbound HTTPS from this machine goes through an inspecting proxy. Tools on the host already trust it and have warm
   caches: mvn (/opt/maven/bin, ~/.m2), node and npm (/opt/node22/bin, ~/.npm), curl, trivy (databases in
   ~/.cache/trivy; do not download them again). Containers do not trust the proxy and must not be given it or its
   certificate. So build the backend jar and the UI bundle on the host (in stack.sh, before the compose build) and copy
   the results into the runtime images; do not download packages inside a Dockerfile (no mvn, npm, apk add or apt-get
   there). Base images listed by `docker images` are already pulled; choose current ones, pinned by digest.
2. The Docker daemon passes HTTP_PROXY and HTTPS_PROXY (http://127.0.0.1:<port>) into every container, and that address
   does not exist inside a container. Health checks and scripts that run inside a container and call another service
   must unset those variables (env -u HTTP_PROXY -u HTTPS_PROXY -u http_proxy -u https_proxy) or list the service names
   in NO_PROXY.
3. Playwright (Python): do not run `playwright install`. Start the browser that is here with
   `chromium.launch(executable_path="/opt/pw-browsers/chromium", args=["--no-sandbox"])`.
4. There is no person to answer questions. Finish the whole task in this one go, and check your work by running it.
5. This input is also sorted per step. Start with `input/steps/README.md` and build sheet by sheet, in its order. The sheets
   hold every decision and story in full, so use `input/decisions/` and `input/specs/stories/` only to look something up.
6. Disk space is short. Watch `df -h /`, stay above 2 GB, and do not pull more base images than you need.
