# Vocabulary Manager

The Vocabulary Manager is the Simpl-Open component that lets the Governance Authority
manage internal vocabularies (Turtle files with versions and a lifecycle status) and
register cached copies of external vocabularies that the validation uses as
dependencies. Consuming services resolve vocabulary references through the search
operations.

## What is in the stack

| Service | Image | Host port | Purpose |
| --- | --- | --- | --- |
| proxy | nginx (built here) | 4433 (UI), 8196 (API) | Serves the UI, proxies `/v1` and `/actuator` to the backend |
| backend | Java 21, Spring Boot 4.1.4 (built here) | none (internal) | The component API under `/v1`, management on port 9090 |
| fuseki | secoresearch/fuseki 6.4.0 | none (internal) | The RDF store, dataset `vocabulary` |
| keycloak | quay.io/keycloak/keycloak 26.8.4 | 127.0.0.1:8193 | Identity provider, realm `simpl` (and `simpl-other` for the wrong-issuer test) |
| backend-store-down | same backend image | 8199 | Second backend whose store is unreachable, for the 503 tests |

## Run

```bash
./stack.sh up          # builds the jar and the UI on the host, starts everything, waits for health
./smoke.sh             # end-to-end smoke of the main flow plus 401 and 403 checks
./stack.sh images      # every image of the stack, one per line
./stack.sh store-down-up    # second backend with an unreachable store on port 8199
./stack.sh store-down-down  # remove it
./stack.sh down        # stop everything
```

`stack.sh up` creates `.env` with random local secrets on first run (D131), renders the
Fuseki `shiro.ini` from it, builds the backend jar with Maven and the UI bundle with npm
on the host, then runs `docker compose up -d --build --wait`. No manual steps.

## Use

- UI: http://localhost:4433 (log in with `ga-admin` or `ga-viewer`, password `Password1!`)
- API: http://localhost:8196/v1 (bearer token from
  `http://localhost:8193/realms/simpl/protocol/openid-connect/token`, client
  `vocabulary-tests`, password grant)
- API contract as served: http://localhost:8196/v1/openapi.yaml
- Health: http://localhost:8196/actuator/health (through the proxy)

## Tests

```bash
cd backend && /opt/maven/bin/mvn verify     # unit and integration tests, JaCoCo report in target/site/jacoco
cd ui && npm run test                       # vitest unit tests of the UI helpers
```

The Playwright end-to-end scripts of the UI are in `../scripts/ui-e2e-main.mjs` and
`../scripts/ui-e2e-flows.mjs` (run them with the node Playwright of this machine while
the stack is up).

## Layout

```
compose.yaml          the stack (project vm-factory-run14-visctl1)
stack.sh              the one entry point
smoke.sh              the smoke script
backend/              the Spring Boot service (src/main, src/test, Dockerfile)
ui/                   the Vue 3 + Vite + TypeScript UI
proxy/                nginx configuration, error pages, the built UI bundle
fuseki/               dataset configuration, assembler, shiro.ini template
keycloak/             realm imports (simpl, simpl-other)
scripts/              backup, restore and UI end-to-end scripts
docs/                 this documentation
```

See `docs/architecture.md` for the design, `docs/api-notes.md` for the API notes,
`TRACEABILITY.md` for the story and decision mapping, `QUALITY.md` for the quality
targets, `DEVIATIONS.md` for the rules not followed and `BUILD-LOG.md` for the honest
build log.
