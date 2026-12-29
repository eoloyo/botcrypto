# Architecture

## Overview

```
Browser                curl / tests
   |                       |
   v                       v
ui nginx :4433  ---- proxy nginx :8196
   |  \/v1               |
   |  \----------------->|
   v                     v
   +-------> backend (1 instance by default, scales to 2; Spring Boot 4.1.2, Java 21) --+
   |                          |                                     |
   |                          | SPARQL over HTTP                    | JWKS + token endpoint
   |                          v                                     v
   |                    fuseki :3030 (TDB2, dataset vocabulary)  keycloak :8193
   |                    internal network only                      realms simpl, simpl-other
   |
   +---- backend-store-down :8199 (same image, store URL unreachable)
```

- The backend is stateless (ARCH-07, D82): all state lives in the Fuseki store,
  so several instances run on one store. Every write is a conditional store
  update guarded on the state the request read (D82). The delivered default is
  one instance because the D92 upload slot limit is per instance; the stack is
  verified working scaled to two (D102).
- The store is on the internal compose network only (D83); no host port.
- The identity provider is Keycloak with the realms, clients and users of
  decision E1, imported at startup from `keycloak/`.
- The UI is same-origin: its nginx serves the SPA and proxies `/v1` to the
  backend (D126). The API proxy on 8196 does the same for direct API calls.

## Request pipeline (backend)

One filter (`RequestPipelineFilter`) runs the decided checks in order and
stops at the first failure (D51, D63, D67, D126, D139, D158, D162, D170, D172):

1. Server rejections as the service answers them: URL too long 414, headers too
   large 431 (D158, D178).
2. Unknown method and TRACE: 405 with the Allow header of the path (D67, D166,
   D172).
3. Firewall: encoded slash or control character in the path: 400 (D67).
4. Routing: known method on an undeclared path 405 with Allow; HEAD and OPTIONS
   on declared paths 405 (D126, D139).
5. Unknown path: 401 without a token, 404 with one (D67, D172).
6. Token 401 (or 503 when the identity provider cannot be reached), role 403.
7. Accept 406, Content-Type 415, body size 413 (1 MB JSON, 6 MB multipart),
   upload slot 503 (D92).
8. The operation itself: shape 400, then 404, then 409, then validation.

Every answer is problem+json, including the rejections of the HTTP server
itself (a Tomcat ErrorReportValve, D158).

## Logical data model, traced to the CDM (D87, D97)

All data lives in one named graph `http://simpl.eu/vocabulary-manager/graph/metadata`
in the Fuseki dataset `vocabulary`. The namespace is
`http://simpl.eu/vocabulary-manager/ns#` (prefix `vm:`). Class names follow the
CDM (`input/cdm/vocabulary-manager-be.md`) where the glossary does not decide
otherwise.

| CDM class | Store representation | Differences from the CDM |
|---|---|---|
| InternalVocabulary | `?v a vm:InternalVocabulary` with `vm:name`, `vm:status`, `vm:latestVersion`, `vm:createdBy`, `vm:creationDate`, `vm:lastUpdateDate`; IRI `urn:vm:vocabulary:<name>` | The CDM lists `description` on the vocabulary; the build stores the description on the version (the API shows the latest version's description), because D26 puts description on the version |
| InternalVocabularyVersion | `?r a vm:InternalVocabularyVersion` with `vm:vocabulary`, `vm:version`, `vm:status`, `vm:description`, `vm:changelog`, `vm:createdBy`, `vm:creationDate`, `vm:lastUpdateDate`, `vm:contentHash`, `vm:contentChunk` (the content, see below); IRI `urn:vm:vocabulary:<name>:version:<n>` | `rdfContent` is stored as base64 chunks plus a SHA-256 hash, not as parsed RDF triples: the content must be served byte-identical as uploaded (D29, D70) |
| ExternalVocabulary | `?e a vm:ExternalVocabulary` with `vm:name`, `vm:namespaceUri`, `vm:namespaceUriKey`, `vm:sourceUri`, `vm:description`, `vm:createdBy`, `vm:creationDate`, `vm:contentHash`, `vm:contentChunk`, and `vm:alias` nodes with `vm:uri`, `vm:uriKey`, `vm:idx`; IRI `urn:vm:external:<name>` | `aliasUris` is modelled as separate alias nodes so each alias keeps its normalized key and its order |
| VocabularyValidationWarning | Not stored; computed per upload and returned in the response (D10) | The CDM lists it as a class; the decisions make warnings a response field, not stored data |
| VocabularySearch, ExternalVocabularySearch | Not stored; request bodies of the search operations | Same as above |
| GovernanceAuthority (actor) | The `createdBy` field carries the token's email claim | The CDM models the actor with an authorityIdentifier; the API exposes the creator email (D27) |

Additional store nodes that are build machinery, not CDM classes:

- Status receipts (`vm:statusReceipt` nodes with `vm:receiptId`,
  `vm:receiptTime`): prove which request wrote a conditional update (D176) and
  are removed once older than one hour.
- Content chunks: `vm:contentChunk` literals `"NNNNNN:<base64 part>"` on the
  version or external vocabulary node. One multi-megabyte literal is slow to
  write in Fuseki (measured, see BUILD-LOG.md), so the content is chunked; the
  zero-padded prefix makes the lexical order the content order.

## Security notes

- Tokens are validated on every call: signature against the realm keys
  (fetched and cached with own timing around Nimbus, D108), issuer, audience
  `vocabulary-manager-be`, expiry with zero clock skew. Wrong issuer or
  audience gives 401 (E7).
- Roles come from the token's realm roles: GA_VOCABULARY_ADMIN may write,
  GA_VOCABULARY_VIEWER may read (D16, D17).
- The store has three users (read, update, admin for the scripts) with Shiro
  role mappings; the store is reachable only from the internal network (D83).
- Secrets are generated by `stack.sh` into `.env` (never committed, D131) and
  rendered into the Fuseki shiro.ini with mode 640.

More in `THREATS.md`.
