# Overview of the steps

This page is made by `check.py` from the step files. Do not edit it by hand.

Compared with:

- process pages: foundations/business-processes, commit 027b831 2026-11-30
- requirements: foundations/requirements, commit 76d687a 2026-12-28
- schema: schema-be openapi/schema_openapi.yaml version 1.36.3, commit cdfb297 2026-11-26
- vocabulary: vocab-be openapi/vocabulary_openapi-tier1.yaml version 1.0.0, commit d17eab9 2026-11-26

## BP02B Manage vocabularies

```mermaid
flowchart LR
  s00("BP02B.00<br/>Consult vocabularies")
  s01["BP02B.01<br/>Create new vocabulary"]
  s02["BP02B.02<br/>Validate vocabulary"]
  s03["BP02B.03<br/>Publish vocabulary"]
  s04["BP02B.04<br/>Create new version of vocabulary"]
  s05["BP02B.05<br/>Deprecate vocabulary version"]
  s06["BP02B.06<br/>Send validation notification"]
  sX1("BP02B.X1<br/>Register external vocabularies")
  sX2("BP02B.X2<br/>Load default vocabularies at start-up")
  s01 --> s02
  s04 --> s02
  s02 -->|passed| s03
  s02 -->|errors or warnings| s06
  s03 -->|older versions| s05
```

Rounded boxes are not steps on the official process page.

| Step | Who | Calls | Tests | Open questions |
|---|---|---|---|---|
| [BP02B.00](BP02B/BP02B.00-consult.yaml) Consult vocabularies | GA_VOCABULARY_VIEWER<br>GA_VOCABULARY_ADMIN | `GET /vocabularies`<br>`POST /vocabularies/searches`<br>`GET /vocabularies/{vocabularyName}`<br>`GET /vocabularies/{vocabularyName}/versions`<br>`GET /vocabularies/{vocabularyName}/versions/{version}`<br>`GET /content/{vocabularyName}`<br>`GET /content/{vocabularyName}/versions/{version}` | 5 | V1 |
| [BP02B.01](BP02B/BP02B.01-create.yaml) Create new vocabulary | GA_VOCABULARY_ADMIN | `POST /vocabularies` | 6 | V2 |
| [BP02B.02](BP02B/BP02B.02-validate.yaml) Validate vocabulary | automatic | `POST /vocabularies`<br>`POST /vocabularies/{vocabularyName}/versions` | 5 | V3, V4, V5 |
| [BP02B.03](BP02B/BP02B.03-publish.yaml) Publish vocabulary | automatic | `POST /vocabularies`<br>`POST /vocabularies/{vocabularyName}/versions` | 3 | none |
| [BP02B.04](BP02B/BP02B.04-new-version.yaml) Create new version of vocabulary | GA_VOCABULARY_ADMIN | `POST /vocabularies/{vocabularyName}/versions` | 6 | V6, V7 |
| [BP02B.05](BP02B/BP02B.05-deprecate.yaml) Deprecate vocabulary version | GA_VOCABULARY_ADMIN | `PATCH /vocabularies/{vocabularyName}`<br>`PATCH /vocabularies/{vocabularyName}/versions/{version}` | 7 | V8, V9 |
| [BP02B.06](BP02B/BP02B.06-report.yaml) Send validation notification | automatic | `POST /vocabularies`<br>`POST /vocabularies/{vocabularyName}/versions` | 3 | V10 |
| [BP02B.X1](BP02B/BP02B.X1-external.yaml) Register external vocabularies | GA_VOCABULARY_ADMIN | `POST /external-vocabularies`<br>`GET /external-vocabularies`<br>`GET /external-vocabularies/{name}`<br>`GET /external-vocabularies/{name}/content`<br>`POST /external-vocabulary/searches`<br>`POST /external-vocabularies/content`<br>`DELETE /external-vocabularies/{name}` | 2 | V11 |
| [BP02B.X2](BP02B/BP02B.X2-defaults.yaml) Load default vocabularies at start-up | automatic | none | 3 | none |

## BP02C Manage resource description schemas

```mermaid
flowchart LR
  s00("BP02C.00<br/>Consult schemas")
  s01["BP02C.01<br/>Create a new schema"]
  s02["BP02C.02<br/>Create a new version of the schema"]
  s03["BP02C.03<br/>Revoke a schema"]
  s04["BP02C.04<br/>Validate the schema"]
  s05["BP02C.05<br/>Publish the schema"]
  s06["BP02C.06<br/>Inform Providers about changes of the schema"]
  s07["BP02C.07<br/>Send report"]
  sX1("BP02C.X1<br/>Load default schemas at start-up")
  s01 --> s04
  s02 --> s04
  s04 -->|passed| s05
  s04 -->|errors or warnings| s07
  s05 --> s06
  s03 --> s06
```

Rounded boxes are not steps on the official process page.

| Step | Who | Calls | Tests | Open questions |
|---|---|---|---|---|
| [BP02C.00](BP02C/BP02C.00-consult.yaml) Consult schemas | GA_SCHEMA_VIEWER<br>GA_SCHEMA_ADMIN | `GET /schemas`<br>`GET /schemas/{schemaName}/versions`<br>`GET /schemas/{schemaName}/{version}`<br>`GET /schemas/{schemaName}` | 6 | S1, S2 |
| [BP02C.01](BP02C/BP02C.01-create.yaml) Create a new schema | GA_SCHEMA_ADMIN | `POST /schemas` | 7 | S3, S4 |
| [BP02C.02](BP02C/BP02C.02-new-version.yaml) Create a new version of the schema | GA_SCHEMA_ADMIN | `POST /schemas/{schemaName}/versions` | 6 | S5, S6, S7 |
| [BP02C.03](BP02C/BP02C.03-revoke.yaml) Revoke a schema | GA_SCHEMA_ADMIN | `PATCH /schemas/{schemaName}` | 6 | S8, S9 |
| [BP02C.04](BP02C/BP02C.04-validate.yaml) Validate the schema | automatic | `POST /schemas`<br>`POST /schemas/{schemaName}/versions` | 5 | S10, S11, S12, S13 |
| [BP02C.05](BP02C/BP02C.05-publish.yaml) Publish the schema | automatic | `POST /schemas`<br>`POST /schemas/{schemaName}/versions` | 2 | S14 |
| [BP02C.06](BP02C/BP02C.06-inform.yaml) Inform Providers about changes of the schema | automatic | `GET /webhooks`<br>`POST /webhooks`<br>`DELETE /webhooks/{webhookId}` | 7 | S15, S16, S17, S18 |
| [BP02C.07](BP02C/BP02C.07-report.yaml) Send report | automatic | `POST /schemas`<br>`POST /schemas/{schemaName}/versions` | 4 | S19 |
| [BP02C.X1](BP02C/BP02C.X1-defaults.yaml) Load default schemas at start-up | automatic | none | 4 | none |

## Open questions and decisions

Each choice is ours, made for this project. None of them is an official Simpl-Open decision.

**V1 (BP02B.00). Which answers does the interface promise when login fails?**

- Requirements SIMPL-18162 and SIMPL-18173 ask for 403.
- The interface file lists neither 401 nor 403 for any call.
- Choice (accepted 2026-12-28): Add 401 and 403 to the interface file, and state that the gateway gives them.

**V2 (BP02B.01). Must the user write a changelog text for the first version?**

- The interface makes changelog required.
- The screen requirement SIMPL-18169 shows a form without a changelog field, so the screen cannot fill it in.
- Choice (accepted 2026-12-28): Make it optional for the first version, with a fixed text "Initial version." (the Schema Manager does this).

**V3 (BP02B.02). Is using a deprecated vocabulary an error or a warning?**

- Requirement SIMPL-18184 says the new version must be refused, naming the deprecated version and advising the latest active one.
- The official check library only adds a warning (deprecatedVocabularyReference), so the version is created.
- Choice (accepted 2026-12-28): Follow the requirement and refuse it.

**V4 (BP02B.02). Does a person also review the vocabulary?**

- The process page says the meaning check may include a manual review.
- No call, status or role exists for it. A valid file is ACTIVE at once.
- Choice (accepted 2026-12-28): Drop the manual review from the process text. No DRAFT status is added.

**V5 (BP02B.02). Must all syntax errors be listed, or only the first?**

- Requirements SIMPL-18181 and SIMPL-18194 ask for the errors, as a list.
- The reader used in the official code stops at the first syntax error.
- Choice (accepted 2026-12-28): Accept the first syntax error only, and write that in the requirement.

**V6 (BP02B.04). Which older versions become deprecated?**

- Requirement SIMPL-18191 says all previous versions.
- The official code changes only the version directly before. An older one that was set back to ACTIVE stays ACTIVE.
- Choice (accepted 2026-12-28): Follow the requirement, all previous versions.

**V7 (BP02B.04). What happens when a new version is added to a deprecated vocabulary?**

- No requirement says anything about it.
- The official code makes the whole vocabulary ACTIVE again without asking.
- Choice (accepted 2026-12-28): Keep that, but show a warning first and write it in the requirement.

**V8 (BP02B.05). What does deprecating a whole vocabulary do to its versions?**

- The process page says full deprecation means that all versions are deprecated.
- The official code changes the vocabulary and its latest version only.
- Choice (accepted 2026-12-28): Deprecate all versions. For the way back, make only the latest version ACTIVE.

**V9 (BP02B.05). Is there an end date for a deprecated vocabulary?**

- The process flow mentions an optional "sunset policy".
- No requirement, field or call describes one.
- Choice (accepted 2026-12-28): Leave it out until somebody writes a requirement.

**V10 (BP02B.06). Is this a report or a notification?**

- The process page calls it a notification, which elsewhere in Simpl-Open means an e-mail or a message.
- The requirements and the interface make it the direct answer to the call.
- Choice (accepted 2026-12-28): Call it "validation report" everywhere.

**V11 (BP02B.X1). Which requirement covers external vocabularies?**

- The process overview says they can be registered and used, and the interface has 7 calls for it.
- No step and no requirement in BP02B describes registering or deleting one.
- Choice (accepted 2026-12-28): Write one requirement, including what happens to vocabularies that use a deleted one.

**S1 (BP02C.00). Does the call "give me the latest schema" exist?**

- Requirements SIMPL-13347, SIMPL-20067 and SIMPL-32788 use GET /schemas/{schemaName}, and the official code has it.
- None of the three official interface files contains it.
- Choice (accepted 2026-12-28): Add it to the interface file.

**S2 (BP02C.00). Which version is "the latest"?**

- The requirements say the latest PUBLISHED version.
- The official code returns the highest version, also when the schema is revoked.
- Choice (accepted 2026-12-28): Follow the requirement. Give 404 when nothing is published.

**S3 (BP02C.01). How does the user learn that the new schema is REVOKED at once?**

- Requirement SIMPL-20686 gives a second schema of the same type the status REVOKED.
- The answer holds only name, version and warnings, so a plain success hides that the schema cannot be used.
- Choice (accepted 2026-12-28): Put the status in the answer and show it on the screen.

**S4 (BP02C.01). Is the first version number "1" or "1.0.0"?**

- Older requirement SIMPL-13353 says 1.0.0.
- Newer requirement SIMPL-20528 and the interface use whole numbers.
- Choice (accepted 2026-12-28): Whole numbers. Mark the older text as replaced.

**S5 (BP02C.02). Who chooses the version number?**

- Older requirements SIMPL-13357 and SIMPL-13358 let the user type a number such as 1.3.0.
- Newer requirements SIMPL-20534 and SIMPL-20770 let the system choose and remove the field.
- Choice (accepted 2026-12-28): The system chooses. Mark the older texts as replaced.

**S6 (BP02C.02). What happens when a new version is added to a revoked schema?**

- No requirement says anything about it.
- The official code keeps the schema REVOKED, but answers that the version is PUBLISHED.
- Choice (accepted 2026-12-28): Keep it REVOKED and say so in the answer. Publishing again is a separate action (BP02C.03).

**S7 (BP02C.02). What happens when exactly the same file and changelog are sent again?**

- No requirement says anything about it.
- The official code answers 201 with the existing version and creates nothing.
- Choice (accepted 2026-12-28): Keep it, but answer 200 instead of 201, and write it in the interface.

**S8 (BP02C.03). Can a revoked schema be published again?**

- Requirements SIMPL-20529 and SIMPL-20530 say yes, and the official code does it.
- The process page and the interface only know revoking. The interface allows no other status word.
- Choice (accepted 2026-12-28): Yes. Add PUBLISHED and answer 409 to the interface, and add a line to the process page.

**S9 (BP02C.03). Does publishing again answer 200 or 201?**

- Requirement SIMPL-20529 says 200.
- Requirement SIMPL-31098 says 201 for a search schema.
- Choice (accepted 2026-12-28): 200 for both, because nothing new is created.

**S10 (BP02C.04). Does Simpl-Open add the default properties, or only check them?**

- The process page says Simpl-Open enriches the schema with default properties.
- The requirements and the official code refuse a schema that does not have them.
- Choice (accepted 2026-12-28): Only check. Change the process text.

**S11 (BP02C.04). Which default properties are required?**

- The requirements refer to a list that is blacked out in the public copy.
- The only readable list is in the check files of the official code.
- Choice (accepted 2026-12-28): Use the list in the official code, and ask for the list to be made public.

**S12 (BP02C.04). What does the user see when the Vocabulary Manager is down?**

- No requirement says anything about it.
- The official check library reports it as a fault in the schema (400), so the user looks for a mistake that is not there.
- Choice (accepted 2026-12-28): Answer 503 with "try again later". Add 503 to the interface.

**S13 (BP02C.04). May a schema use a deprecated vocabulary?**

- The process flow of BP02B says future schemas should not use it.
- No schema requirement says what to do. The official check library gives a warning.
- Choice (accepted 2026-12-28): Keep the warning. Write it in a requirement, together with V3.

**S14 (BP02C.05). How does a published schema reach the catalogue?**

- The process page says the schema is published in the data space catalogue.
- The Schema Manager only stores it and announces it. The catalogue must subscribe (BP02C.06).
- Choice (accepted 2026-12-28): Write in the process that the catalogue fetches the schema after the announcement.

**S15 (BP02C.06). Is a "New Schema Published" mail sent when the new schema is REVOKED at once?**

- Requirement SIMPL-33694 asks for the mail when a schema is successfully published.
- The official code sends that mail always, also when the status is REVOKED, and then a second one: revoked.
- Choice (accepted 2026-12-28): Send no mail, because nothing changes for Providers.

**S16 (BP02C.06). Who gets the e-mail?**

- Requirement SIMPL-14712 says the address comes from a setting.
- The official code looks up all participants with a Provider role and mails each of them.
- Choice (accepted 2026-12-28): Keep the lookup, because SIMPL-33694 asks for all Providers.

**S17 (BP02C.06). Must a subscription with an unreachable address be refused?**

- Requirement SIMPL-21835 says yes.
- The official code checks only that it looks like a web address.
- Choice (accepted 2026-12-28): Follow the requirement, with a short test call.

**S18 (BP02C.06). Must the e-mail hold instructions and links?**

- Requirements SIMPL-14712 and SIMPL-33694 ask for relevant instructions or links.
- The mail in the official code has none.
- Choice (accepted 2026-12-28): Add one link to the schema version.

**S19 (BP02C.07). What is the text for a missing property?**

- Requirement SIMPL-14796 says "Mandatory properties error".
- Requirement SIMPL-24173 says "Default Properties Error" for the same case on the screen. The official code uses both texts.
- Choice (accepted 2026-12-28): Use "Mandatory properties error" in both. A separate field with a fixed code would be better than text.

## Gaps found by the script

### Answers we need that the interface does not list (12)

- BP02B.00: our rule uses answer 401, the interface does not list it
- BP02B.00: our rule uses answer 403, the interface does not list it
- BP02B.01: our rule uses answer 401, the interface does not list it
- BP02B.01: our rule uses answer 403, the interface does not list it
- BP02B.04: our rule uses answer 401, the interface does not list it
- BP02B.04: our rule uses answer 403, the interface does not list it
- BP02B.05: our rule uses answer 401, the interface does not list it
- BP02B.05: our rule uses answer 403, the interface does not list it
- BP02B.X1: our rule uses answer 401, the interface does not list it
- BP02B.X1: our rule uses answer 403, the interface does not list it
- BP02C.03: our rule uses answer 409, the interface does not list it
- BP02C.04: our rule uses answer 503, the interface does not list it

### Answers in the interface that no rule explains (0)

None.

### Calls in the interface that belong to no step (9)

- schema: DELETE /metadataQualityProfiles/{metadataQualityProfileName} is in the interface, but in no step
- schema: GET /schemas/{schemaName}/qualityProfiles/active is in the interface, but in no step
- schema: GET /vocabularies is in the interface, but in no step
- schema: GET /vocabularies/{vocabularyName}/versions is in the interface, but in no step
- schema: GET /vocabularies/{vocabularyName}/versions/{version} is in the interface, but in no step
- schema: PATCH /metadataQualityProfiles/{metadataQualityProfileName} is in the interface, but in no step
- schema: PATCH /vocabularies/{vocabularyName} is in the interface, but in no step
- schema: POST /vocabularies is in the interface, but in no step
- schema: POST /vocabularies/{vocabularyName}/versions is in the interface, but in no step

### Requirements that no step file uses (4)

- SIMPL-224 (Ready for DG Acceptance): Integrate the Schema Creation with the Frontend
- SIMPL-36420 (PBI INTERNAL QA): Governance Authority makes DCAT-AP baseline schemas available
- SIMPL-36424 (PBI INTERNAL QA): Provider publishes a resource description using a DCAT-AP schema
- SIMPL-36427 (PBI INTERNAL QA): Consumer finds and consumes DCAT-AP resource descriptions
