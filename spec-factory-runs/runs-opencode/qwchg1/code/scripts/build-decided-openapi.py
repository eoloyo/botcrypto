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
# D211: changelog is optional on POST /vocabularies; left out it stores 'Initial version.'.
cvp = sch["CreateVocabularyPayload"]
cvp["required"] = [f for f in cvp.get("required", []) if f != "changelog"]
cvp["properties"]["changelog"]["description"] = (
    "Optional (D211). Left out, version 1 stores 'Initial version.'. "
    "1 to 1000 characters after trimming when sent (D37).")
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

# 4b. D212: the warning code deprecatedVocabularyReference is no longer returned; a deprecated
# reference is a blocking validation error. No example may show it as a warning.
def rewrite_warning(node):
    if isinstance(node, dict):
        if node.get("code") == "deprecatedVocabularyReference":
            node["code"] = "externalReferenceSkipped"
            node["description"] = (
                "Cannot resolve external namespace 'http://purl.org/dc/terms/' "
                "because no cached external vocabulary is registered.")
            node["location"] = "prefix 'dcterms' -> 'http://purl.org/dc/terms/'"
        for value in node.values():
            rewrite_warning(value)
    elif isinstance(node, list):
        for value in node:
            rewrite_warning(value)

rewrite_warning(d)
warn = sch["VocabularyValidationWarning"]["properties"]
warn["code"]["example"] = "externalReferenceSkipped"
warn["code"]["description"] = (
    "Machine-readable warning code. deprecatedVocabularyReference is no longer returned (D212).")
warn["description"]["example"] = (
    "Cannot resolve external namespace 'http://purl.org/dc/terms/' "
    "because no cached external vocabulary is registered.")
warn["location"]["example"] = "prefix 'dcterms' -> 'http://purl.org/dc/terms/'"

# 5. The decided differences as documentation (D79, D110).
notes = """
## Decided changes against the published contract (D79, D110)

This document is the contract as decided for this build. The differences to the
published tier 1 contract are expected by the fuzzing step (fuzz-known.yaml).

Stricter than published: 401 and 403 on every secured operation (D17); pageSize
at most 100 (D22); name 3 to 64 characters with pattern on create (D37);
description and changelog 1 to 1000 characters after trimming (D37, D56); a
reference to an effectively deprecated internal version is a blocking validation
error, not a warning (D212); unknown fields, unknown or repeated query
parameters and parts with an empty name are rejected (D21, D52, D70, D121); a
version form field is rejected (D7); search array sizes and totals are bounded
(D38); at most 20 aliasUris, no duplicates (D56); absolute URIs only (D73); the
file must be valid, non-empty Turtle (D9, D70); invalid path values give 400
(D49); 406 on an unacceptable Accept (D63); 405 on undeclared methods (D67); a
multipart request is at most 6 MB and the vocabularyFile part at most 5 MB
(D15, D76); a JSON body is at most 1 MB (D150); more than 64 multipart parts
give 400 (D110).

Wider than published: the name filter pattern is relaxed (D19); createdBy is
present on version objects (D27); validationWarnings is always present (D10);
latestVersionHref is always filled (D5); the 201 body carries createdBy and
latestVersionHref and aliasUris is always present in responses (D110); paging
links put page and pageSize first (D110); the changelog may be left out on
POST /vocabularies, which then stores 'Initial version.' (D211).
"""
d["info"]["description"] = (d["info"].get("description", "") + notes).strip()

tmp = DST + ".tmp"
with open(tmp, "w") as f:
    yaml.dump(d, f, sort_keys=False, allow_unicode=True, width=140)
os.replace(tmp, DST)
print("written", DST, os.path.getsize(DST), "bytes")
