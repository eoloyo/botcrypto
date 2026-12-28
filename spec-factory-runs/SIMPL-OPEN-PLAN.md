# Building all of Simpl-Open from its architecture

Plan, 28 December 2026. A private experiment, not a project of the European Commission or of a Simpl-Open supplier.

Source: the public Simpl-Open architecture documents, as collected in Barry Nauta's
[simpl-local](https://github.com/barrynauta/simpl-local) (folder `documentation-restructure`, commit 09f5ba73, 15 December 2026). Nearly
every page there says "work in progress, yet to be validated", so each fact needs a check before it steers a build.

## In short

- **The architecture is good enough to steer the work.** It names the processes, the parts, and 42 interface files of 21 parts.
- **Build along the processes, not part by part.** Each stage ends with something a data space can do, tested from end to end.
- **Start with the Schema Manager and the Vocabulary Manager together.** Builds of both exist. They pass their own tests, but from
  the code they do not fit together yet (see Stage 0). That is the problem to solve before anything bigger.

## The model: four layers

| Layer | Question it answers | Where the architecture has it |
|---|---|---|
| Process | What must a data space be able to do? | 14 business processes (BP01 to BP13) and 4 supporting ones (SA01 to SA04) |
| Role | Who runs what? | Five kinds of agent: Governance Authority, Consumer, and providers of data, applications and infrastructure |
| Part | Which software does it? | 6 dimensions, then capabilities, services and 107 solution folders |
| Interface | How do parts talk? | 36 OpenAPI files and 6 for events; between organisations, the Data Space Protocol |

The 107 are folders, not products to build: libraries, screens, planned items and doubles are among them.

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

## Which parts each process needs

From the "dynamic view" of each process. A dot means that the view names the part.

| Part | BP02 set up | BP03 join | BP05B publish | BP06 search | BP07 contract | BP09A use data | BP08 / BP09B infrastructure, applications |
|---|---|---|---|---|---|---|---|
| Schema Manager | ● | | ● | ● | | | |
| Onboarding, identity, attributes, users and roles | | ● | | | | | |
| Catalogue | | | ● | ● | | ● | ● |
| Catalogue client | | | | ● | | ● | ● |
| Description editor (SD tooling) | | | ● | | | | |
| Signer and wallet | | | ● | | ● | | ● |
| Connector | | | ● | | ● | ● | ● |
| Contract Manager, credential issuer | | | | | ● | | |
| Infrastructure provisioner | | | | | | | ● |

The **connector** (5 processes) and the **catalogue** (4) carry most of the chain. The Vocabulary Manager is missing from the view of
BP02, although BP02 names "manage vocabularies" as a step.

## Take it or build it

| Approach | Parts |
|---|---|
| **Take as is** | Keycloak (login), EJBCA (certificates), OpenBao or Vault (secrets), Kafka, PostgreSQL, Dagster, Argo CD, Crossplane |
| **Take and configure** | Eclipse connector (EDC), XFSC catalogue and signer |
| **Build in the factory** | Vocabulary Manager, Schema Manager, onboarding, users and roles, description editor, catalogue client, Contract Manager, notifications |
| **Specialists decide** | Identity provider, attributes, gateways, credential issuer, wallet: mistakes here break the trust of the whole data space |

## Stages

Every stage ends with one automatic test over all its parts, and nothing next starts before that test passes.

| Stage | Result | Parts | What exists in the factory project |
|---|---|---|---|
| **0. Fit** | A schema that uses a vocabulary is accepted, a wrong one refused | Vocabulary Manager, Schema Manager (BP02) | Both built. Schema Manager run 3: good enough. Vocabulary Manager: 658 of 668 in our copy, repair running |
| **1. Publish and find** | A provider publishes, a consumer finds it | + catalogue, client, description editor, signer (BP05B, BP06) | Catalogue: decisions and an early build |
| **2. Join** | An organisation joins with real certificates | + onboarding, identity, users and roles (BP03) | Onboarding: one run; off-boarding run 8: good enough |
| **3. Agree** | Both sides sign a contract | + connector, Contract Manager, issuer, wallet (BP07) | Contracts: decisions and early builds |
| **4. Use** | The consumer gets the data; then applications and infrastructure | + provisioning, orchestration (BP09A, BP08, BP09B) | Nothing |
| **5. Run** | Monitoring, audit, administration | (BP12, BP13) | Nothing |

Until stage 2, a test login replaces the real identity parts.

## Stage 0 in detail

**What fits:** both parts work from the same Vocabulary Manager interface file; the two copies are identical. The Schema
Manager asks which vocabularies exist and refuses a schema that uses an unknown one.

**What does not fit yet**

| # | Finding | Evidence | Needed |
|---|---|---|---|
| 1 | The Vocabulary Manager refuses every call without a login token (401). The Schema Manager sends none | Interface file: login on all operations. Schema Manager run 3, `SdkSemanticCheck.java`: a plain client without a token | **A decision:** does the Schema Manager log in, or is it trusted inside the network? |
| 2 | They were never run together | Its decision D42: the tests use a stand-in with fixed answers. Five scenarios on this were not run at first | Run them together |
| 3 | Both must use the same public address for vocabularies | D42 fixes `https://authority.example/vocabulary-manager`; each build has its own setting | One shared setting |
| 4 | The Vocabulary Manager sends no events | Its decision D45: others must ask | Confirm that this is enough when a vocabulary is withdrawn |

Finding 1 comes from reading the code and the interface file. The two were not started together yet.

**The joint test**
1. Publish a vocabulary. 2. Publish a schema that uses it: accepted. 3. Use a term that does not exist: refused, with the reason.
4. Withdraw the vocabulary: the next schema gets the agreed warning or error. 5. Stop the Vocabulary Manager: a clear message, nothing stored.

**Order of work**
1. A person decides finding 1. 2. Take the repaired Vocabulary Manager and Schema Manager run 3. 3. Start both on one machine and run the five
tests; the first run should fail on finding 1. 4. One repair round. 5. Record what the factory lacks for work on several parts.

**Cost:** our last whole build cost about 5 USD at list prices, plus several hours. Joining two existing builds should cost less. For
later stages I give no total: the number of decisions people must take decides it, and the Vocabulary Manager alone has 224 of them.

## What the factory needs for this

1. **One place for shared interfaces.** Every part takes the same file; a change shows which parts it touches.
2. **Stand-ins checked against the real part,** login included. This would have shown finding 1.
3. **A joint test per process,** kept apart from the code writers, like the tests of one part.
4. **An impact list:** requirement, decision, part, test. The architecture links 129 requirements to parts; 37 of them touch more than one.
5. **A steering screen** (Kestra, for example) once several parts are built side by side. Not needed for stage 0.

**Maintain:** a bug becomes a failing test, then a fix, then the joint tests of every process that uses the part.
**Extend:** change the specification, look up the touched parts, extend those builds, then repeat the same joint tests.

## Gaps in the architecture to settle

- Parts named in a process, without a folder of their own: a policy filter for search (BP06), a policy engine (BP09), an infrastructure orchestrator (BP09B).
- The agents of the application and infrastructure providers: "composition not yet documented".
- The specification behind these pages dates from 20 April 2026 and covers Release 3.0. Later releases need a fresh look.
