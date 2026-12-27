# Vocabulary Manager

Simpl-Open Vocabulary Manager backend and UI.

## Start

```bash
bash stack.sh up
```

This creates local secrets in `.env` (0600), builds the backend jar and UI bundle on the host, renders the local Fuseki `shiro.ini`, builds/pins the images, and starts the stack on:

- API: `http://localhost:18196/v1`
- UI: `http://localhost:14433`
- Keycloak: `http://localhost:18193` (bound to 127.0.0.1)
- Store-down backend: `http://localhost:18199/v1` after `bash stack.sh store-down-up`

Other commands: `bash stack.sh down`, `status`, `logs`, `store-down-down`.

## Verify

```bash
bash smoke.sh
cd backend && mvn verify
cd ui && npm run build
```

See `docs/` for the data model, SHACL physical shapes, openapi-decided contract, traceability, reuse, quality, deviations and security scan.
