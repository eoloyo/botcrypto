# Building all of Simpl-Open from its architecture

Plan, 28 December 2026. A private experiment, not a project of the European Commission or of a Simpl-Open supplier.

Corrected the same day after a [full check of the processes and the architecture](SIMPL-OPEN-CHECK.md) against the official source on
code.europa.eu. That page lists what was read and what was not. The first version of this plan used Barry Nauta's older copy.

## In short

- **Do not rebuild what already exists.** Official code exists for most parts, under an open licence (EUPL). Of 991 user stories, 912 are marked
  ready for a check or for acceptance.
- **Use the factory where something is missing or must change:** billing, audit, off-boarding, the DOME link, and later changes.
- **Use the official parts as the yardstick.** The same joint tests run on the official part and on a factory build.
- **Still work along the processes.** Each stage ends with something a data space can do, tested from end to end.
- **Settle five contradictions first.** Two of them touch stage 0, one blocks the contract stage.

**The choice for a person:** this plan (official base, factory for the gaps), or rebuilding everything as an experiment. The second teaches
more about the factory, but it costs far more and gives a second version that must be maintained next to the official one.

## The model: four layers

| Layer | Question it answers | Where the architecture has it |
|---|---|---|
| Process | What must a data space be able to do? | 28 processes: 18 business (BP) and 10 supporting (SA), 197 steps |
| Role | Who runs what? | Five kinds of agent: Governance Authority, Consumer, and providers of data, applications and infrastructure |
| Part | Which software does it? | 6 dimensions, then capabilities and services; 460 projects on code.europa.eu |
| Interface | How do parts talk? | An interface catalogue numbered to 33; between organisations, the Tier 2 Gateway and the Data Space Protocol |

The 460 are projects, not products to build: libraries, screens, tests, empty pages and older copies are among them.

```mermaid
flowchart LR
  subgraph GA[Governance Authority]
    VM[Vocabulary Manager] --> SM[Schema Manager]
    ID[Onboarding and identity]
    CAT[Catalogue]
  end
  subgraph P[Provider]
    SD[Description editor]
    PC[Connector] --- PCM[Contract Manager]
  end
  subgraph C[Consumer]
    CC[Catalogue client]
    CON[Connector] --- CCM[Contract Manager]
  end
  SM -- schemas --> SD
  SD -- signed description --> CAT
  CC -- search --> CAT
  CON <-- "contract and data (Data Space Protocol)" --> PC
  ID -. certificates .-> P
  ID -. certificates .-> C
```

This is my summary of the main lines. The files per process have the detail.

The step by step table, with part and interface, is in the [check](SIMPL-OPEN-CHECK.md). The **connector** and the **catalogue** carry most of the
chain from publishing to use.

## Take it or build it

| Approach | Parts |
|---|---|
| **Take as is** | Keycloak, EJBCA, OpenBao, Kafka, PostgreSQL, Fuseki, Dagster, Superset, Apprise |
| **Take the official part, test it with our joint tests** | Vocabulary Manager, Schema Manager, SD Tooling, catalogue and search, connector, Contract Manager, onboarding, Users & Roles, consent, quality scoring, provisioning |
| **Build in the factory: no part named, or not implemented** | Billing (BP02E, BP10, BP14, SA11), audit (BP12D), off-boarding, DOME link (BP02F, BP02G, SA12) |
| **Specialists decide** | Identity provider, attributes, gateways, credential issuer, wallet: mistakes here break the trust of the whole data space |

The gaps are real: the official projects named billing, invoicing, settlement, monetisation, DOME, audit and off-boarding contain no code
(looked on 28 December). Contract management after signing (BP11) is in between: 13 of its 14 user stories are only defined, but the contract
service says that it already watches the use of a contract. Look again before a gap is built: the official team may have started.

## Stages

Every stage ends with one automatic test over all its parts, and nothing next starts before that test passes.

| Stage | Result | Processes | Settle first |
|---|---|---|---|
| **0. Fit** | A schema that uses a vocabulary is accepted, a wrong one refused. Same test on the factory pair and the official pair | BP02B, BP02C | Login between parts; how a change is announced |
| **1. Publish and find** | A provider publishes, a consumer finds it | BP05B, BP06, SA06 | What a revoked schema means for published descriptions |
| **2. Join** | An organisation joins with real certificates, and can leave | BP02A, BP03, SA03, SA10, off-boarding | Off-boarding has no process text |
| **3. Agree** | Both sides sign a contract | BP07, BP11, SA09 | How the signed credential reaches the other side; who signs first |
| **4. Use** | The consumer gets the data; then applications and infrastructure | BP09A, BP08, BP09B, SA01, SA02, SA04, SA08 | Two provider agents have no chart yet |
| **5. Pay and watch** | Fees, billing, monitoring, audit | BP02E, BP10, BP14, SA11, BP12 | No parts or interfaces described |
| **6. Marketplace** | Exchange with DOME | BP02F, BP02G, SA12 | Same; BP15 is missing |

Stages 1 to 4 need a Kubernetes cluster for the official parts. The installation guide asks, for a test set-up, two machines of 4 processors
and 16 GB for each agent with the common parts.

## Stage 0 in detail

**What fits:** both parts work from the same Vocabulary Manager interface file; the two copies are identical. The Schema
Manager asks which vocabularies exist and refuses a schema that uses an unknown one.

**What does not fit yet**

| # | Finding | Evidence | Needed |
|---|---|---|---|
| 1 | The Vocabulary Manager refuses every call without a login token (401). The Schema Manager sends none | Interface file: login on all operations. Schema Manager run 3, `SdkSemanticCheck.java`: a plain client without a token. The official Schema Manager does the same, but the official Vocabulary Manager has no such check: the gateway does it | **A decision,** see below |
| 2 | They were never run together | Its decision D42: the tests use a stand-in with fixed answers. Five scenarios on this were not run at first | Run them together |
| 3 | Both must use the same public address for vocabularies | D42 fixes `https://authority.example/vocabulary-manager`; each build has its own setting | One shared setting |
| 4 | The Vocabulary Manager sends no events | Its decision D45: others must ask | Confirm that this is enough when a vocabulary is withdrawn |

**The decision on finding 1.** The official decision (ADR-05) wants a token on every call between parts, taken from Keycloak. The official
code does not do that yet. My advice is to follow the decision: the Schema Manager gets its own login with the role `GA_VOCABULARY_VIEWER`,
which exists already. That is also the safer choice. A switch can turn the check off for a comparison with the official pair.

Finding 1 comes from reading the code and the interface file. The two were not started together yet.

**The joint test**
1. Publish a vocabulary. 2. Publish a schema that uses it: accepted. 3. Use a term that does not exist: refused, with the reason.
4. Withdraw the vocabulary: the next schema gets the agreed warning or error. 5. Stop the Vocabulary Manager: a clear message, nothing stored.

**Order of work**
1. A person decides finding 1. 2. Take the repaired Vocabulary Manager and Schema Manager run 3. 3. Start both on one machine and run the five
tests; the first run should fail on finding 1. 4. One repair round. 5. Run the same tests on the official pair. 6. Record what the factory lacks for work on several parts.

**Cost:** our last whole build cost about 5 USD at list prices, plus several hours. Joining two existing builds should cost less. For
later stages I give no total: the number of decisions people must take decides it, and the Vocabulary Manager alone has 224 of them.

## What the factory needs for this

1. **One place for shared interfaces.** Every part takes the same file; a change shows which parts it touches.
2. **Stand-ins checked against the real part,** login included. This would have shown finding 1.
3. **A joint test per process,** kept apart from the code writers, like the tests of one part.
4. **An impact list:** requirement, decision, part, test. The older copy links 129 requirements to parts; 37 of them touch more than one.
5. **A steering screen** (Kestra, for example) once several parts are built side by side. Not needed for stage 0.

**Maintain:** a bug becomes a failing test, then a fix, then the joint tests of every process that uses the part.
**Extend:** change the specification, look up the touched parts, extend those builds, then repeat the same joint tests.

6. **A watch on the official source.** 115 requirement items were added since Barry's copy of 8 December. A script can list what changed and
   which part it touches.

## Gaps in the architecture to settle

The [check](SIMPL-OPEN-CHECK.md) lists 24, with sources. These five come first:

1. Login between parts: the decision, the interface file and the code disagree.
2. The signed contract credential has no agreed way to the other side.
3. None of the 23 data models is approved.
4. Notifications: a direct call or Kafka.
5. "Schema changed" is described in three ways.
