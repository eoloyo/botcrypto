# Check of all Simpl-Open processes and the architecture

28 December 2026. A private study, not a document of the European Commission or of a Simpl-Open supplier.

## In short

- **The current official source has 28 processes, not 18,** with 197 numbered steps. Two of them (BP01, BP13) have no steps at all.
- **For 7 of the 28 processes I found no software part named,** besides the 2 empty ones. Most are about money and audit.
- **There is a lot of official software already.** Of 991 user stories, 912 are marked ready for a check or for acceptance.
  The Vocabulary Manager and the Schema Manager both exist as code under the EUPL licence. I did not run them.
- **24 contradictions and gaps** are listed below. Five should be settled before anything is built on them.
- **The plan changes:** use the official parts as the base and the yardstick, and use the factory for the gaps.
  See [SIMPL-OPEN-PLAN.md](SIMPL-OPEN-PLAN.md).

## What was read

All sources are public, under `code.europa.eu/simpl/simpl-open`.

| Source | Version | How it was checked |
|---|---|---|
| `foundations/business-processes` | develop 027b831, 30 Nov 2026 | Overview, steps and flows of all 28 read. Very long lines, mostly in diagrams, were cut. Actors, assumptions and most prerequisites skipped |
| `foundations/architecture` | main c6ad1c7, 3 Dec 2026 | Read: interfaces, login, functional view, technology, capability map (most), decisions (the longer ones partly) |
| Same, the large specification (82,000 words) | same | Only its structure and some searches |
| Same, the ArchiMate model (5,259 files) | same | By script: parts per process |
| `foundations/non-functional-requirements` | main b71d016, 15 Sep 2026 | List of all 15; details of about half |
| `foundations/requirements` | main 76d687a, 28 Dec 2026 | Counted by script (1,991 items); only a few read |
| Projects for billing, invoicing, settlement, monetisation, DOME, audit, off-boarding | Sep to Dec 2026 | File lists: none contains code |
| `cross-cutting/agents` | main, Dec 2026 | Which parts each agent installs; the login rules of the Governance Authority |
| Vocabulary Manager and Schema Manager, code | d17eab9 and cdfb297, 26 Nov 2026 | Interface files and the call between the two |

Not read: guidelines for coding and DevSecOps, the user manual, the code of the other parts. Nothing was started or tested.

## 1. The processes, step by step

**Who:** GA = Governance Authority, P = Provider, C = Consumer, All = any participant. **#** = number in the official interface catalogue.
Unless noted, a user's call goes from the screen through the Tier 1 Gateway (inside one organisation).
Calls between organisations go through the Tier 2 Gateway (certificates). "Not named" means that I found no part in the texts or the model.

### Setting up the data space

| Step | Who | What | Part | Interface |
|---|---|---|---|---|
| **BP01** | GA | Define governance | Page is empty | None |
| **BP02A** .01 | GA | Identity attributes | Security Attributes Provider | #16 `/identityAttributes` |
| .02 | GA | Templates for joining | Onboarding | #18 `/onboardingProcedureTemplates` |
| .03 | GA | Security settings (encryption, token expiry) | Not named | Not named |
| **BP02B** .01, .04 | GA | New vocabulary, new version | Vocabulary Manager, Fuseki | #8 "TBD"; in the code: `POST /vocabularies`, `POST …/versions` |
| .02, .06 | GA | Validate, report problems | Vocabulary Manager | Answer to the same call |
| .03, .05 | GA | Publish, deprecate | Vocabulary Manager | `PATCH /vocabularies/{name}` and `…/versions/{version}` |
| **BP02C** .01, .02 | GA | New schema, new version | Schema Manager | #7 `POST /schemas`, `POST …/versions` |
| .04, .07 | GA | Validate, report problems | Schema Manager, which asks the Vocabulary Manager | Direct internal call, see contradiction 1 |
| .03, .05 | GA | Revoke, publish | Schema Manager | #7 `PATCH /schemas/{name}` |
| .06 | GA | Tell the providers | Schema Manager, notifications | Contradictory, see 4 and 5 |
| **BP02D** (flow only, no page) | GA | Trust another data space | Identity Provider, attributes | #17 `/trustedAuthorities`, `/trustorAuthorities` |
| **BP02E** .01 to .14 | GA, All | Fees: model, rules for late payment, versions, acceptance | **Not named** | None |
| **BP02F** .01 to .05 | GA | Join the DOME marketplace | **Not named** | None |
| **BP02G** .01 | GA | Allow search in DOME | **Not named** | None |

### Joining

| Step | Who | What | Part | Interface |
|---|---|---|---|---|
| **BP03A** .01 | Applicant | Request to join | Onboarding, Users & Roles, Keycloak | #18 `POST /onboardingRequests` |
| .02, .04 | Applicant, GA | Accept the fee model, start billing | **Not named** | None |
| .03, .05, .11, .12 | GA | Review, attributes, tell the applicant | Onboarding, Identity Provider, attributes | #18, #17 `POST /participants`, #16 |
| .06 | Applicant | Install the agent | The installation charts per agent | None |
| .07 | Applicant | Make a key pair | Authentication Provider, vault | #14 `POST /keypairs/generate` |
| .08, .09 | GA | Create and hand over the certificate | Identity Provider, EJBCA | #17 `PUT …/csr`, `POST …/credentials` |
| .10 | Applicant | Install the certificate | Authentication Provider | #14; then the login key by Tier 2: #17 `PUT /tierOnePublicKey` |
| **BP03B** .01, .03 | All | Manage roles and users | Users & Roles, Keycloak | #15 `/roles`, `/users` |
| .02 | All | Connect the organisation's own login | Keycloak | OpenID Connect |
| **BP03C** .01, .02 | End user, manager | Ask for a role, decide | Users & Roles | #15 (role requests) |
| .03, .04 | Manager | Tell the user | Notification Service | #29 |
| **SA03** .01 to .03 | GA | Revoke, suspend, reactivate a certificate | Identity Provider, EJBCA | #17 `PATCH /credentials/{id}` |
| .04 | GA | Change attributes | Security Attributes Provider | #16 |
| .05, .06 | GA, All | Renew and install | Identity Provider, Authentication Provider | #17 `POST /credentials/renew` (Tier 2), #14 |
| **SA10** (flow only) | Applicant, GA | Delete an account or a request | Onboarding, Keycloak | #18; event `onboardingRequestDeletedEvent` |

### Publishing and finding

| Step | Who | What | Part | Interface |
|---|---|---|---|---|
| **BP05B** .01 to .03, .08 to .10 | P | Write or change a description, with policies | SD Tooling, Schema Sync Adapter | #1 `POST /selfDescriptions/enriched`, `GET /policies/…`; #4 |
| .04 | P | Sign and submit | SD Tooling, Signer, connector, wallet | #1 `POST …/publications`, #5 `/v1/sign`, #2 |
| .05 to .07 | GA, P | Validate, repair, publish | Validation API, Catalogue, Quality Scoring | #3, #9 `POST /self-descriptions` (Tier 2) |
| .11, .13, .14 | P, GA | Revoke | Catalogue | #9 `POST …/revoke` |
| .12, .15 | P, GA | Tell the consumers | Not named | None |
| **BP06** .01, .04 | C | Search, see results | Catalogue client | #6 `GET /selfDescriptions`, `POST …/advanced` |
| .02, .03, .11 | GA | Filter by policy, search, collect | Query Mapper Adapter, Catalogue | #12 (Tier 2), #9 `POST /query` |
| .05 to .10 | Two GAs | Search in another data space | Not named | None (only the schema is decided, ADR 008) |
| .12 | GA | Search in DOME | **Not named** | None |
| **SA06** .01 to .06 | GA | Quality rules | Schema Manager | `/metadataQualityProfiles` (not in the catalogue) |
| .07, .08 | GA | Score again, tell all | Quality Scoring, Catalogue, notifications | A queue; not in the catalogue |
| **SA12** .01, .02 | GA | Publish AI services in DOME, retire them | **Not named** | None |

### Agreeing and paying

| Step | Who | What | Part | Interface |
|---|---|---|---|---|
| **BP07** .01 | C | Ask for an offer | Contract Consumption Service, connector | #28 `POST /connectorCatalog/assets`, `POST /contracts` |
| .02 to .04 | P | Check policy and existing contract, make the offer | Connector, Contract Manager | Data Space Protocol, #24 |
| .05 to .07 | C | Read, sign, store | Contract Manager, credential issuer, signer, wallet | #24, #27 "under investigation", #5 |
| .08 to .10 | P | Check, sign, store | Same parts on the provider's side | Same; events by Kafka |
| .11, .12 | P, C | Tell the consumer, who confirms | Connector, Contract Manager | **Handover not decided**, see 2 |
| **SA09** .01 to .03 | P | Consent: create, withdraw, reactivate | Consent Management | #33 `/consentAssertions` |
| .04 | P | Tell the consumers | Consent Management, contract part | Event by Kafka, then e-mail |
| **BP10** .01 to .04 | P, C | Prepare, hand over and store billing data | **Not named** | None |
| .05 | P | Enforce the contract | "BP11": no such page | None |
| **BP14** | GA | Umbrella of BP14A and BP14B | | |
| **BP14A** .01 to .04 | GA, All | Notice a fee, store and send billing data | **Not named** | None (invoices are made outside Simpl-Open) |
| **BP14B** .01 to .04 | GA | Payment status, warnings, restrictions | **Not named** | None |
| **SA11** .01 to .06 | GA, All | Change tier or period | **Not named** | None |

### Using

| Step | Who | What | Part | Interface |
|---|---|---|---|---|
| **BP08** .01 | C | Ask for infrastructure | Catalogue client, connector, Triggering Module | #23 `POST /scripts/trigger` |
| .02, .03 | P | Create and configure it | Script Execution, message broker, Infrastructure Provisioner | #23, Kafka |
| .04, .06 | P | Send access or an error | Access Management | E-mail |
| .05 | C | Use it | Outside Simpl-Open | None |
| **SA04** .01 to .08 | P | Templates and scripts | Triggering Module | #23 `/templates`, `/scripts` |
| **BP09A** .01 | C | Ask for the data | Contract Consumption, EDC Connector Adapter | #28 and #2 `POST /transfers` |
| .02, .03 | P, C | Hand over, use | Connector (data plane, S3) | Data Space Protocol |
| **BP09B** .01, .02 | C, P | Ask for an application, check the policy | Contract Consumption, connector with policy engine | #28, #2 |
| .03, .05 to .07 | P, C | Give access or instructions, deploy | Asset Orchestrator, Dagster, Semaphore with Ansible | #31 (GraphQL) |
| .04 | P | With infrastructure | See BP08 | #23 |
| .08 | C | Use it | Outside Simpl-Open | None |
| **SA01** .01 to .06 | P, C | Data workflows | Dagster, Asset Orchestrator | #31 |
| **SA02** .01 to .10 | P, C | Clean, combine, protect, profile, show data | Processing and anonymisation libraries on Dagster, YData, Superset | #31; libraries |
| **SA08** .01 to .06 | P | Application workflows | Same engine as SA01; the diagram names no part | #31 |

### Running

| Step | Who | What | Part | Interface |
|---|---|---|---|---|
| **BP12B** .01 to .09 | All | Logs, metrics, dashboards, alerts, reports | Filebeat, Metricbeat, Logstash, Elasticsearch, Kibana, reporting | Files and pipelines; no catalogue number |
| **BP12D** .01 to .08 | GA, All | Audit rules, requests, evidence, alerts | **Not named** in the process; the `audit-processor` project is empty | None |
| **BP13** | All | Network, encryption, continuity, set-up | No process text; 8 separate requirements | None |

The 7 processes without a part: BP10, BP12D, BP14, BP14A, BP14B, SA11 and SA12. The parts E, F and G of BP02 have none either.

## 2. Contradictions and gaps

**A = settle before building on it.** B = settle before that process is built. C = a slip in the text.

| # | Weight | What | Where |
|---|---|---|---|
| 1 | **A** | **Login between parts has three answers.** An accepted decision says every service must check the token itself, also between services. The interface file asks for login on every call. The official code does neither: the gateway checks the roles, the Schema Manager calls the Vocabulary Manager directly without a token, and I found no check of the token in that service | Legacy ADR-05; `vocabulary_openapi-tier1.yaml`; gateway `values.yaml`; `SemanticValidationConfig.java` |
| 2 | **A** | **A contract cannot be completed as described.** Each side must check the other side's signed credential, but "there is no mechanism yet to transfer it". The solution is only proposed | BP07.09 and .12; ADR 009 (21 Oct 2026) |
| 3 | **A** | **Nothing is approved in the data models.** All 23 are "in review, not approved for delivery", while the rules say that every interface must have one | `cdm-register/cdm-index.md`; `api-guidelines.md` |
| 4 | **A** | **Notifications: two opposite designs.** The decision of June 2026 is a direct call to Apprise. The interface catalogue lists only Kafka, and the capability map still says "asynchronous" | ADR 005 replaces legacy ADR-03; catalogue #29; `capability-map.md` |
| 5 | **A** | **"Schema changed" is described in three ways:** an event `schema-changed`, a web call `POST /schemas/events`, and the events `SchemaPublished` and `SchemaRevoked`. The search page even says that the copy is updated by hand | Catalogue #4 and #7; BP02C, BP05B and BP06 flows |
| 6 | B | The interface of the Vocabulary Manager is "TBD" and lists `removeVocabulary`. The process says "deprecation does not mean deletion". The real interface file has 19 operations and no delete for own vocabularies | Catalogue #8; BP02B; interface file |
| 7 | B | BP11 is called "contract enforcement" in BP10, but its 67 requirement items are about managing a contract. It has no process page | BP10.05; requirement SIMPL-27777 |
| 8 | B | SA12 refers to BP15 and BP15A, which do not exist | SA12 |
| 9 | B | A new version of a vocabulary makes the old one "deprecated" (still usable); a new version of a schema makes the old one "revoked" (blocked). The effect on descriptions already published is not explained | BP02B.03, BP02C.05 |
| 10 | B | Who signs first? The steps say the consumer, the flow issues the provider's credential first | BP07.06 to .09; BP07 flow, step 4 |
| 11 | B | The contract is called "legally binding", while the current signature is "not a legally valid one" | BP07; assumption ASM-06 |
| 12 | B | Terms cannot be negotiated, but the flow of BP09A negotiates conditions and prices | BP07 note; BP09A flow, step 5 |
| 13 | B | BP09A needs a contract, but in the current release "the existence of the contract is not checked" | BP09A flow |
| 14 | B | Consent must be checked at contract and use. BP07 does not mention it; BP09A has a requirement for it (9A.4) but no step | SA09; BP07; BP09A |
| 15 | B | Consent Management belongs to the Governance Authority (roles table) or the data provider (parts table), and is installed at providers and consumers | Login document; `agent-iaa` charts |
| 16 | B | "All five agents have a chart", but those of the application and infrastructure provider contain only a template text | `deployment-view.md`; the two repositories |
| 17 | B | "All communication between agents goes through the connectors", but search and identity use the Tier 2 Gateway | ASM-07; BP06 and BP03A flows |
| 18 | B | BP14B blocks publishing and searching for late payers. No interface in the catalogue does that | BP14B.03; interface catalogue |
| 19 | B | Joining includes fees and billing since September; the flow has neither and says that notifications are not included | BP03A.02 and .04; BP03A flow |
| 20 | B | Off-boarding is "not yet implemented", and no process describes it. Barry's factory has a build that he rates good enough | `offboarding` project page |
| 21 | B | Tier 2 login has two designs side by side: signed proofs, and verifiable credentials | BP02D flow |
| 22 | C | Calls in the flow of BP09A (`/contract/negotiation/start`, `/transfer/start`) differ from the catalogue (`/contracts`, `/transfers`) | BP09A technical flow; catalogue #2 and #28 |
| 23 | C | Roles are read from `realm_access` in the Schema Manager code; the login document puts them in `client-roles` | `RoleUtil.java`; login document |
| 24 | C | Copy errors: contract roles described as "Vocabulary Viewer"; BP09B points to BP08 steps one number too high; numbers 10, 11, 19 and 26 are missing in the catalogue | Login document; BP09B.04; catalogue |

The process pages also carry their own lists of defects in the source. Those are not repeated here, except 7 and 8.

## 3. Official source and Barry's copy

[simpl-local](https://github.com/barrynauta/simpl-local), commit 09f5ba73, holds two copies of different age.

| | Official | Barry's copy |
|---|---|---|
| Process pages | 28 | 18, in `documentation-restructure` |
| Requirements | 1,991 items | 1,876 items (8 Dec), in `Requirements`; the titles of all shared items are equal |
| Only in the official source | 115 requirement items | Nothing extra found |
| Architecture | 3 December 2026, with ADR 001 to 009 | Specification of 20 April 2026, with the older decisions only |
| Vocabulary Manager interface | d17eab9, 26 November | **Identical file** |
| Schema Manager interface | cdfb297, 26 November | **Identical file** |

**New as process pages:** BP10, BP14, BP14A, BP14B, SA06, SA08, SA09, SA10, SA11, SA12, and inside BP02 the parts E, F and G.
Barry's newer `Requirements` folder does cover BP10, BP11, SA06, SA08, SA09 and SA10.

**New for the Vocabulary Manager:** requirement SIMPL-36391 (9 November 2026) wants default vocabularies loaded at start-up. I did not find it
in the specification that the factory builds are made from.

**So:** the two builds that exist still follow the current interface files. The older part is the picture around them.

## 4. What this changes in the plan

1. **Base:** official code exists for most parts, so rebuilding everything is not the shortest way to a complete, maintained Simpl-Open.
2. **Yardstick:** an official part can run next to a factory build. The same tests on both show where the build, the test or the text is wrong.
3. **Stage 0:** the login question now has facts. The official set-up trusts the internal network; the official decision does not.
4. **Best work for the factory:** billing, audit, off-boarding and the DOME link. The official projects for these contain no code yet.
5. **First clear up the five A items.** 1 and 5 touch stage 0. 2 blocks the contract stage.
