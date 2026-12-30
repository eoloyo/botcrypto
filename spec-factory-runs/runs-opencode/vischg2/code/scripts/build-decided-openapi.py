#!/usr/bin/env python3
"""Builds openapi-decided.yaml from the published contract plus the decided
changes of D79 and D110. Run from the build/input directory's parent; writes
atomically so a concurrent build never reads a partial file."""
import yaml
import sys
import os

SRC = "input/specs/api/vocabulary_openapi-tier1.yaml"
DST = "work/backend/src/main/resources/openapi-decided.yaml"

d = yaml.safe_load(open(SRC))
sch = d["components"]["schemas"]
params = d["components"]["parameters"]

PROBLEM = {"$ref": "#/components/schemas/Problem"}

def problem_response(description):
    return {
        "description": description,
        "content": {"application/problem+json": {"schema": PROBLEM}},
    }

# 1. Every secured operation answers 401 and 403 (D17). Health stays public.
for path, ops in d["paths"].items():
    if path == "/health":
        continue
    for method, op in ops.items():
        if not isinstance(op, dict) or "responses" not in op:
            continue
        op["responses"].setdefault("401", problem_response("No token, an invalid token, or a token for another issuer or audience (D17)."))
        op["responses"].setdefault("403", problem_response("The token is valid but the user lacks the role the operation needs (D17)."))

# 2. pageSize at most 100 (D22).
params["PageSizeQuery"]["schema"]["maximum"] = 100
params["PageSizeQuery"]["description"] = "Number of items per page, at most 100 (D22)."

# 3. description and changelog 1 to 1000 characters after trimming (D37, D56).
for name in ("CreateVocabularyPayload", "CreateNewVocabularyVersionPayload"):
    props = sch[name]["properties"]
    for field in ("description", "changelog"):
        if field in props:
            props[field]["minLength"] = 1
            props[field]["maxLength"] = 1000
            props[field]["description"] = (props[field].get("description", "") + " 1 to 1000 characters after trimming (D37).").strip()
ext = sch["CreateExternalVocabularyPayload"]["properties"]
if "description" in ext:
    ext["description"]["maxLength"] = 1000
if "aliasUris" in ext:
    ext["aliasUris"]["maxItems"] = 20
    ext["aliasUris"]["description"] = (ext["aliasUris"].get("description", "") + " At most 20, no duplicates (D56).").strip()

# 4. Wider response fields (D5, D10, D27, D110).
vm = sch["VocabularyMetadata"]
vm["properties"]["createdBy"] = {"type": "string", "example": "johndoe@example.com", "description": "Always present (D27)."}
vm["properties"]["validationWarnings"] = {
    "type": "array",
    "items": {"$ref": "#/components/schemas/VocabularyValidationWarning"},
    "description": "Always present, empty when there are no warnings (D10).",
}
vm["properties"]["latestVersionHref"].pop("nullable", None)
vm["required"] = sorted(set(vm.get("required", []) + ["createdBy", "validationWarnings", "latestVersionHref"]))

vv = sch["VocabularyVersionMetadataResponse"]
vv["properties"]["createdBy"] = {"type": "string", "example": "johndoe@example.com", "description": "Always present (D27)."}
vv["required"] = sorted(set(vv.get("required", []) + ["createdBy", "validationWarnings"]))

sch["ExternalVocabulary"]["required"] = sorted(set(sch["ExternalVocabulary"].get("required", []) + ["aliasUris"]))

# 6. D211: the changelog is optional on creation; version 1 then gets 'Initial version.'.
# POST .../versions keeps the changelog required (D37).
create = sch["CreateVocabularyPayload"]
create["required"] = [f for f in create.get("required", []) if f != "changelog"]
create["properties"]["changelog"]["description"] = (
    "Optional on creation (D211): when the field is left out, version 1 gets the changelog "
    "'Initial version.'. When the field is sent, 1 to 1000 characters after trimming (D37); "
    "an empty or blank changelog is refused."
)

# 7. D212: a reference to an effectively deprecated internal version is a blocking
# semantic error (rule S8) in the 400 VocabularyValidationProblem, no longer a warning;
# the warning code deprecatedVocabularyReference is no longer returned. The warning
# examples now show externalReferenceSkipped.
def replace_deprecated_warning_examples(node):
    if isinstance(node, dict):
        if node.get("code") == "deprecatedVocabularyReference":
            node["code"] = "externalReferenceSkipped"
            node["description"] = (
                "Cannot resolve external namespace 'http://example.com/ns#' because no cached"
                " external vocabulary is registered."
            )
            node["location"] = "prefix 'ex' -> 'http://example.com/ns#'"
        for value in node.values():
            replace_deprecated_warning_examples(value)
    elif isinstance(node, list):
        for value in node:
            replace_deprecated_warning_examples(value)

replace_deprecated_warning_examples(d)
warn = sch["VocabularyValidationWarning"]["properties"]
warn["code"]["example"] = "externalReferenceSkipped"
warn["code"]["description"] = "Machine-readable warning code. Closed set: externalReferenceSkipped (D10, D212)."
warn["description"]["example"] = (
    "Cannot resolve external namespace 'http://example.com/ns#' because no cached external"
    " vocabulary is registered."
)

# 5. The decided differences as documentation (D79, D110).
notes = """
## Decided changes against the published contract (D79, D110)

This document is the contract as decided for this build. The differences to the
published tier 1 contract are expected by the fuzzing step (fuzz-known.yaml).

Stricter than published: 401 and 403 on every secured operation (D17); pageSize
at most 100 (D22); name 3 to 64 characters with pattern on create (D37);
description and changelog 1 to 1000 characters after trimming (D37, D56);
unknown fields and unknown or repeated query parameters are rejected (D21, D52);
a part with an empty name is ignored as a field but counts towards the part
limit (D121, D215); a version form field is rejected (D7); search array sizes
and totals are bounded (D38); at most 20 aliasUris, no duplicates (D56);
absolute URIs only (D73); the file must be valid, non-empty Turtle (D9, D70);
invalid path values give 400 (D49); 406 on an unacceptable Accept (D63); 405 on
undeclared methods (D67); a multipart request is at most 6 MB and the
vocabularyFile part at most 5 MB (D15, D76); a JSON body is at most 1 MB
(D150); more than 64 multipart parts give 400 with one issue in body named
body, before the unknown-field check, and every part counts, also a part with
an empty name and the file (D110, D169, D215).

Wider than published: the name filter pattern is relaxed (D19); createdBy is
present on version objects (D27); validationWarnings is always present (D10);
latestVersionHref is always filled (D5); the 201 body carries createdBy and
latestVersionHref and aliasUris is always present in responses (D110); paging
links put page and pageSize first (D110).

Newest decisions (D211 to D214, they win over every other text): the changelog
is optional on POST /vocabularies and version 1 then gets 'Initial version.'
(D211); a reference to an effectively deprecated internal version is a blocking
semantic error in the 400 VocabularyValidationProblem, and the warning code
deprecatedVocabularyReference is no longer returned (D212); a new version makes
a DEPRECATED vocabulary ACTIVE again (D213); a vocabulary status PATCH cascades
to its versions (D214).

Newest decisions (D215 and D216, they win over every other text, change 1
included): every part of a multipart request counts towards the limit of 64
parts, also a part with an empty name and the file, on every operation that
takes multipart form data, and more than 64 parts give 400 with one issue in
body named body before the unknown-field check, the size check still first
(D215); PATCH /vocabularies/{vocabularyName}/versions/{version} to ACTIVE is
refused while the vocabulary is DEPRECATED with 409 and the detail "Vocabulary
'<Name>' is deprecated. Set the vocabulary to ACTIVE first.", nothing changes,
no status and no date, and the same rule holds when both requests arrive at the
same time (D216).
"""
d["info"]["description"] = (d["info"].get("description", "") + notes).strip()

tmp = DST + ".tmp"
with open(tmp, "w") as f:
    yaml.dump(d, f, sort_keys=False, allow_unicode=True, width=140)
os.replace(tmp, DST)
print("written", DST, os.path.getsize(DST), "bytes")
