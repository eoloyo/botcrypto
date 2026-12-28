#!/usr/bin/env python3
"""Apply the decided contract changes (D79, D91, D110, D116, D125, D150,
D169, D182, D203) to the published OpenAPI and write openapi-decided.yaml."""
import copy
import sys
from pathlib import Path

import yaml

SRC = Path(sys.argv[1] if len(sys.argv) > 1 else "../input/specs/api/vocabulary_openapi-tier1.yaml")
OUT = Path(sys.argv[2] if len(sys.argv) > 2 else "docs/openapi-decided.yaml")

doc = yaml.safe_load(SRC.read_text())
doc.setdefault("info", {})
doc["info"]["description"] = (
    doc["info"].get("description", "").strip()
    + "\n\nDecided contract (D87): this file is the published OpenAPI with the changes of "
    "D79, D91, D110, D116, D125, D150, D169, D182 and D203 applied. Secured operations "
    "carry 401, 403 and 503. All integers are format int32 with their maximum. Unknown "
    "query parameters and unknown request fields get 400 (D21, D52); undeclared methods "
    "on a declared path get 405 with Allow (D67, D139); unknown and internal paths get "
    "401 without a token and 404 with one (D67, D155, D172); malformed encoding gets "
    "400, an overlong URL 414 and oversized headers 431 (D158, D178)."
)

schemas = doc["components"]["schemas"]
params = doc["components"]["parameters"]
responses = doc["components"]["responses"]

# --- New response components -------------------------------------------------
problem_ref = {"$ref": "#/components/schemas/Problem"}


def problem_response(description, example):
    return {
        "description": description,
        "content": {"application/problem+json": {"schema": problem_ref, "example": example}},
    }


responses["UnauthorizedResponse"] = problem_response(
    "Unauthorized. No token, an invalid token, or a token with the wrong issuer or audience.",
    {
        "type": "urn:problem-type:simpl:unauthorized",
        "title": "Unauthorized",
        "status": 401,
        "detail": "Authentication is required.",
        "instance": "urn:uuid:123e4567-e89b-12d3-a456-426614174000",
    },
)
responses["ForbiddenResponse"] = problem_response(
    "Forbidden. The token is valid but the user lacks the role of the operation.",
    {
        "type": "urn:problem-type:simpl:forbidden",
        "title": "Forbidden",
        "status": 403,
        "detail": "The user is not allowed to perform this action.",
        "instance": "urn:uuid:123e4567-e89b-12d3-a456-426614174000",
    },
)
responses["ServiceUnavailableResponse"] = {
    "description": "Service Unavailable. The store, the identity provider or the upload slots are not available.",
    "headers": {
        "Retry-After": {
            "description": "Seconds after which the client may retry.",
            "schema": {"type": "integer", "format": "int32", "minimum": 1, "maximum": 2147483647, "example": 5},
        }
    },
    "content": {
        "application/problem+json": {
            "schema": problem_ref,
            "example": {
                "type": "urn:problem-type:belgif:serviceUnavailable",
                "href": "https://www.belgif.be/specification/rest/api-guide/problems/serviceUnavailable.html",
                "title": "Service Unavailable",
                "status": 503,
                "detail": "The vocabulary store is not available. Retry later.",
                "instance": "urn:uuid:123e4567-e89b-12d3-a456-426614174000",
            },
        }
    },
}
responses["UploadTooLargeResponse"] = {
    "description": (
        "Payload too large: a vocabularyFile part above 5 MB (one issue), a multipart request "
        "above 6 MB (no issues) or a JSON request body above 1 MB (no issues)."
    ),
    "content": {
        "application/problem+json": {
            "schema": problem_ref,
            "examples": {
                "fileOver5Mb": {
                    "value": {
                        "type": "urn:problem-type:simpl:payloadTooLarge",
                        "title": "Payload Too Large",
                        "status": 413,
                        "detail": "Uploaded vocabulary file is too large. The maximum allowed upload size is 5 MB. Please upload a smaller Turtle file.",
                        "instance": "urn:uuid:123e4567-e89b-12d3-a456-426614174000",
                        "issues": [
                            {
                                "type": "urn:problem-type:belgif:input-validation:invalidInput",
                                "href": "https://www.belgif.be/specification/rest/api-guide/issues/invalidInput.html",
                                "title": "Invalid input",
                                "detail": "Uploaded vocabulary file is too large. The maximum allowed upload size is 5 MB. Please upload a smaller Turtle file.",
                                "in": "body",
                                "name": "vocabularyFile",
                            }
                        ],
                    }
                },
                "requestOver6Mb": {
                    "value": {
                        "type": "urn:problem-type:simpl:payloadTooLarge",
                        "title": "Payload Too Large",
                        "status": 413,
                        "detail": "The request body is larger than 6 MB.",
                        "instance": "urn:uuid:123e4567-e89b-12d3-a456-426614174000",
                    }
                },
                "jsonOver1Mb": {
                    "value": {
                        "type": "urn:problem-type:simpl:payloadTooLarge",
                        "title": "Payload Too Large",
                        "status": 413,
                        "detail": "The request body is larger than 1 MB.",
                        "instance": "urn:uuid:123e4567-e89b-12d3-a456-426614174000",
                    }
                },
            },
        }
    },
}
responses["MethodNotAllowedResponse"] = problem_response(
    "Method Not Allowed. The path is declared but the method is not, or the method is unknown.",
    {
        "type": "urn:problem-type:simpl:methodNotAllowed",
        "title": "Method Not Allowed",
        "status": 405,
        "detail": "Method is not allowed.",
        "instance": "urn:uuid:123e4567-e89b-12d3-a456-426614174000",
    },
)

# --- Parameters --------------------------------------------------------------
params["VocabularyNameQuery"]["description"] = (
    "Filter by vocabulary name: case-insensitive contains match (D19)."
)
params["VocabularyNameQuery"]["schema"] = {
    "type": "string",
    "minLength": 1,
    "maxLength": 64,
    "pattern": "^[A-Za-z0-9]+$",
}
for key in ("CreationDateQuery", "LastUpdatedQuery"):
    params[key]["schema"] = {
        "oneOf": [
            {"type": "string", "format": "date", "pattern": "^\\d{4}-\\d{2}-\\d{2}$"},
            {"type": "string", "format": "date-time"},
        ],
        "example": "2024-03-01T00:00:00Z",
        "description": "A date (YYYY-MM-DD) matches the whole UTC day; a date-time matches to the second. A missing offset is read as UTC (D20, D110).",
    }
params["PageQuery"]["schema"] = {
    "type": "integer",
    "format": "int32",
    "default": 1,
    "minimum": 1,
    "maximum": 2147483647,
}
params["PageSizeQuery"]["schema"] = {
    "type": "integer",
    "format": "int32",
    "default": 20,
    "minimum": 1,
    "maximum": 100,
}

int32_pos = {"type": "integer", "format": "int32", "minimum": 1, "maximum": 2147483647}

# --- Version path parameters in operations ----------------------------------
for path, ops in doc["paths"].items():
    for method, op in ops.items():
        if not isinstance(op, dict):
            continue
        for p in op.get("parameters", []):
            if isinstance(p, dict) and p.get("name") == "version":
                p["schema"] = dict(int32_pos)

# --- Schemas -----------------------------------------------------------------
schemas["Problem"]["properties"]["status"] = {
    "type": "integer",
    "format": "int32",
    "minimum": 400,
    "maximum": 599,
}
schemas["ProblemIssue"]["properties"]["in"]["enum"] = ["body", "header", "path", "query"]
schemas["VocabularyValidationWarning"]["properties"]["code"]["enum"] = [
    "externalReferenceSkipped",
    "deprecatedVocabularyReference",
    "semanticReasoningSkipped",
]
schemas["VocabularyValidationWarning"]["description"] = (
    "A non-blocking warning returned in validationWarnings on a successful creation. "
    "The closed set of codes is externalReferenceSkipped, deprecatedVocabularyReference "
    "and the reserved semanticReasoningSkipped (D10)."
)

schemas["CreateVocabularyPayload"]["additionalProperties"] = False
schemas["CreateVocabularyPayload"]["properties"]["vocabularyFile"] = {
    "type": "string",
    "format": "binary",
    "description": "Vocabulary file in Turtle format (text/turtle, RDF 1.1), non-empty and at most 5 MB (D9, D15, D70).",
    "x-media-type": "text/turtle",
}
schemas["CreateVocabularyPayload"]["properties"]["description"] = {
    "type": "string",
    "minLength": 1,
    "maxLength": 1000,
    "example": "Vocabulary defining healthcare resource types.",
    "description": "Required, 1 to 1000 characters after trimming (D37).",
}
schemas["CreateVocabularyPayload"]["properties"]["changelog"] = {
    "type": "string",
    "minLength": 1,
    "maxLength": 1000,
    "example": "Initial version.",
    "description": "Required, 1 to 1000 characters after trimming (D37).",
}

schemas["CreateNewVocabularyVersionPayload"]["additionalProperties"] = False
schemas["CreateNewVocabularyVersionPayload"]["properties"]["vocabularyFile"] = {
    "type": "string",
    "format": "binary",
    "description": "Vocabulary file in Turtle format (text/turtle, RDF 1.1), non-empty and at most 5 MB (D9, D15, D70).",
    "x-media-type": "text/turtle",
}
schemas["CreateNewVocabularyVersionPayload"]["properties"]["description"] = {
    "type": "string",
    "minLength": 1,
    "maxLength": 1000,
    "example": "Vocabulary defining healthcare resource types with extended diagnostics.",
    "description": "Required, 1 to 1000 characters after trimming (D37).",
}
schemas["CreateNewVocabularyVersionPayload"]["properties"]["changelog"] = {
    "type": "string",
    "minLength": 1,
    "maxLength": 1000,
    "example": "Added new concept scheme for diagnostics.",
    "description": "Required, 1 to 1000 characters after trimming (D37).",
}
schemas["CreateNewVocabularyVersionPayload"]["description"] = (
    "Submit only the content and metadata for the new version. Do not include a `version` field "
    "(D7, D52); the API assigns it automatically."
)

schemas["CreateExternalVocabularyPayload"]["additionalProperties"] = False
schemas["CreateExternalVocabularyPayload"]["properties"]["vocabularyFile"] = {
    "type": "string",
    "format": "binary",
    "description": "External vocabulary file in Turtle format (text/turtle, RDF 1.1), non-empty and at most 5 MB (D30, D70).",
    "x-media-type": "text/turtle",
}
schemas["CreateExternalVocabularyPayload"]["properties"]["aliasUris"] = {
    "type": "array",
    "description": "Optional alternate namespace URIs matched during validation. At most 20 entries; no duplicate and none equal to namespaceUri after normalization (D56).",
    "maxItems": 20,
    "items": {"type": "string", "format": "uri"},
    "example": ["https://purl.org/dc/terms/"],
}
schemas["CreateExternalVocabularyPayload"]["properties"]["description"] = {
    "type": "string",
    "maxLength": 1000,
    "example": "Cached copy of DCMI Metadata Terms for validation.",
    "description": "Optional, at most 1000 characters after trimming (D56).",
}
schemas["CreateExternalVocabularyPayload"]["properties"]["namespaceUri"]["description"] = (
    "Absolute URI (RFC 3986); stored and returned exactly as sent (D73)."
)
schemas["CreateExternalVocabularyPayload"]["properties"]["sourceUri"]["description"] = (
    "Absolute URI (RFC 3986); stored and returned exactly as sent (D73)."
)

schemas["ExternalVocabularyContentRequest"]["additionalProperties"] = False
schemas["VocabularyStatusPatchRequest"]["additionalProperties"] = False

schemas["ExternalVocabularySearchRequest"]["properties"]["namespaceUris"]["minItems"] = 1
schemas["ExternalVocabularySearchRequest"]["properties"]["namespaceUris"]["maxItems"] = 100
schemas["ExternalVocabularySearchRequest"]["properties"]["aliasUris"]["minItems"] = 1
schemas["ExternalVocabularySearchRequest"]["properties"]["aliasUris"]["maxItems"] = 100
schemas["ExternalVocabularySearchRequest"]["description"] = (
    "Submit exactly one single-value search criterion, or one batch request with at least one "
    "namespace URI or alias URI candidate (D38). At most 100 URIs in total; each array has 1 to "
    "100 entries when present. The response is not paged and carries no links (D153)."
)

schemas["VocabularySearchRequest"]["properties"]["items"]["maxItems"] = 100
schemas["VocabularySearchRequest"]["properties"]["items"]["description"] = (
    "1 to 100 references (D38, D205)."
)
schemas["VocabularySearchItemRequest"]["properties"]["version"] = {
    "type": "integer",
    "format": "int32",
    "minimum": 1,
    "maximum": 2147483647,
    "description": "Omit to resolve latest vocabulary metadata.",
    "example": 1,
}

schemas["CollectionPage"]["properties"]["page"] = {
    "type": "integer",
    "format": "int32",
    "minimum": 1,
    "maximum": 2147483647,
    "example": 1,
}
schemas["CollectionPage"]["properties"]["totalPages"] = {
    "type": "integer",
    "format": "int32",
    "minimum": 0,
    "maximum": 2147483647,
    "example": 2,
}
schemas["CollectionPage"]["properties"]["total"] = {
    "type": "integer",
    "format": "int32",
    "minimum": 0,
    "maximum": 2147483647,
    "example": 5,
}
schemas["CollectionPage"]["properties"]["pageSize"] = {
    "type": "integer",
    "format": "int32",
    "minimum": 1,
    "maximum": 100,
    "example": 20,
}
schemas["CollectionPage"]["description"] = (
    "Paging envelope. Search responses carry page 1, pageSize 100, total = number of results, "
    "totalPages 1 when results exist and 0 when none, and no links (D38, D153). Paging links "
    "keep every request parameter and put page and pageSize first (D78, D110)."
)

schemas["VocabularySearchItem"]["properties"]["version"] = {
    "type": "integer",
    "format": "int32",
    "minimum": 1,
    "maximum": 2147483647,
    "example": 3,
}
schemas["VocabularySearchItem"]["properties"]["href"]["description"] = (
    "For a result with latest true this is /vocabularies/<Name>/versions/<n> of the latest version (D184)."
)

schemas["VocabularyCategory"]["properties"]["version"] = {
    "type": "integer",
    "format": "int32",
    "minimum": 1,
    "maximum": 2147483647,
    "example": 2,
}

schemas["VocabularyMetadata"]["properties"]["latestVersionHref"] = {
    "type": "string",
    "description": "Always filled with the href of the latest version, also on the latest version itself (D5).",
    "example": "/vocabularies/HealthcareVocabulary/versions/3",
}
schemas["VocabularyMetadata"]["properties"]["version"] = {
    "type": "integer",
    "format": "int32",
    "minimum": 1,
    "maximum": 2147483647,
    "example": 2,
}
schemas["VocabularyMetadata"]["properties"]["createdBy"] = {
    "type": "string",
    "description": "Creator of the version: email claim of the token, or preferred_username (D27).",
    "example": "johndoe@example.com",
}
schemas["VocabularyMetadata"]["properties"]["description"]["maxLength"] = 1000
schemas["VocabularyMetadata"]["properties"]["changelog"]["maxLength"] = 1000

schemas["VocabularyVersionMetadataResponse"]["properties"]["contentHref"] = {
    "type": "string",
    "format": "uri",
    "example": "https://authority.example/vocabulary-manager/content/HealthcareVocabulary/versions/2",
}
schemas["VocabularyVersionMetadataResponse"]["properties"]["latestVersionHref"] = {
    "type": "string",
    "description": "Always filled with the href of the latest version, also on the latest version itself (D5).",
    "example": "/vocabularies/HealthcareVocabulary/versions/3",
}
schemas["VocabularyVersionMetadataResponse"]["properties"]["version"] = {
    "type": "integer",
    "format": "int32",
    "minimum": 1,
    "maximum": 2147483647,
    "example": 2,
}
schemas["VocabularyVersionMetadataResponse"]["properties"]["createdBy"] = {
    "type": "string",
    "description": "Creator of the version: email claim of the token, or preferred_username (D27).",
    "example": "johndoe@example.com",
}
schemas["VocabularyVersionMetadataResponse"]["properties"]["description"]["maxLength"] = 1000
schemas["VocabularyVersionMetadataResponse"]["properties"]["changelog"]["maxLength"] = 1000
schemas["VocabularyVersionMetadataResponse"]["properties"]["validationWarnings"] = {
    "type": "array",
    "description": "Always present, empty when there are no warnings (D10).",
    "items": {"$ref": "#/components/schemas/VocabularyValidationWarning"},
    "example": [
        {
            "code": "deprecatedVocabularyReference",
            "description": "Referenced internal vocabulary 'LegacyVocabulary' version 1 is deprecated.",
            "location": "prefix 'legacy' -> 'https://authority.example/vocabulary-manager/content/LegacyVocabulary/versions/1#'",
        }
    ],
}
schemas["VocabularyVersionMetadataResponse"]["required"] = ["validationWarnings"]
schemas["VocabularyVersionMetadataResponse"]["description"] = (
    "A vocabulary version plus the validationWarnings of the creation response (D26); "
    "validationWarnings is always present (D10), and createdBy and latestVersionHref are included (D27, D5)."
)

schemas["ExternalVocabulary"]["properties"]["aliasUris"] = {
    "type": "array",
    "description": "Aliases in the order sent; always present, an empty list when none (D73, D110).",
    "items": {"type": "string", "format": "uri"},
    "example": ["https://purl.org/dc/terms"],
}
schemas["ExternalVocabulary"]["required"] = ["aliasUris"]
schemas["ExternalVocabulary"]["properties"]["description"]["maxLength"] = 1000

# External vocabulary 404s use ExternalVocabularyNotFoundResponse (D41, D66).
for path in ("/external-vocabularies/{name}", "/external-vocabularies/{name}/content"):
    for method, op in doc["paths"].get(path, {}).items():
        if isinstance(op, dict) and "404" in op.get("responses", {}):
            op["responses"]["404"] = {"$ref": "#/components/responses/ExternalVocabularyNotFoundResponse"}
responses["ExternalVocabularyNotFoundResponse"]["description"] = (
    "External vocabulary or external vocabulary content was not found. For a path with a name the "
    "detail is \"External vocabulary with name '<Name>' was not found.\" with one issue in path name "
    "name; for POST /external-vocabularies/content it is \"External vocabulary with namespaceUri "
    "'<uri>' was not found.\" with one issue in body name namespaceUri (D41, D66)."
)

# --- Operation responses -----------------------------------------------------
secured = ("/health",)
for path, ops in doc["paths"].items():
    for method, op in ops.items():
        if not isinstance(op, dict):
            continue
        res = op.setdefault("responses", {})
        is_public = op.get("security") == []
        if not is_public:
            res.setdefault("401", {"$ref": "#/components/responses/UnauthorizedResponse"})
            res.setdefault("403", {"$ref": "#/components/responses/ForbiddenResponse"})
            res.setdefault("503", {"$ref": "#/components/responses/ServiceUnavailableResponse"})
        has_body = "requestBody" in op
        if has_body:
            res.setdefault("413", {"$ref": "#/components/responses/UploadTooLargeResponse"})
            # A request body must state 415 for a wrong media type.
            res.setdefault("415", {"$ref": "#/components/responses/UnsupportedMediaTypeResponse"})
        if path == "/health":
            res.setdefault("400", {"$ref": "#/components/responses/BadRequestResponse"})
        if path == "/vocabularies/{vocabularyName}/versions" and method == "post":
            res.setdefault("409", {"$ref": "#/components/responses/ConflictResponse"})
        # Keep responses ordered: sort status keys ascending.
        op["responses"] = dict(sorted(res.items(), key=lambda kv: int(kv[0])))

# Add encoding for the vocabularyFile part in multipart request bodies.
for path, ops in doc["paths"].items():
    for method, op in ops.items():
        if not isinstance(op, dict):
            continue
        rb = op.get("requestBody")
        if not rb:
            continue
        for media, content in rb.get("content", {}).items():
            if media == "multipart/form-data":
                content.setdefault("encoding", {})["vocabularyFile"] = {"contentType": "text/turtle"}

OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text(yaml.safe_dump(doc, sort_keys=False, allow_unicode=True, width=120))
print("wrote", OUT, "bytes", OUT.stat().st_size)
