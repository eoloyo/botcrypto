import json
import os
import re
from pathlib import Path
from urllib.parse import urlsplit


FIXTURES = Path(__file__).resolve().parents[2] / "fixtures"


def render(context, value):
    if not isinstance(value, str):
        return value

    def replace(match):
        key = match.group(1)
        if key == "run":
            return context.run_id
        if key == "contentBase":
            return os.getenv("CONTENT_BASE_URL", "https://authority.example/vocabulary-manager").rstrip("/")
        if key == "apiUrl":
            return context.api.base_url
        if key == "identityProviderOrigin":
            parsed = urlsplit(os.getenv("TOKEN_URL", "http://127.0.0.1:18193/realms/simpl/protocol/openid-connect/token"))
            return parsed.scheme + "://" + parsed.netloc
        if key == "upperRun":
            return context.run_id.upper()
        if key == "dq":
            return '"'
        if key.startswith("creation:"):
            return context.created_versions[key.split(":", 1)[1]][0]["creationDate"]
        if key.startswith("creationDay:"):
            return context.created_versions[key.split(":", 1)[1]][0]["creationDate"][:10]
        if key.startswith("creationNaive:"):
            return context.created_versions[key.split(":", 1)[1]][0]["creationDate"].removesuffix("Z")
        if key.startswith("updated:"):
            return context.created_versions[key.split(":", 1)[1]][-1]["lastUpdateDate"]
        if key.startswith("updatedDay:"):
            return context.created_versions[key.split(":", 1)[1]][-1]["lastUpdateDate"][:10]
        if key.startswith("namespace:"):
            return namespace(context, key.split(":", 1)[1])
        if key.startswith("upper:"):
            return name(context, key.split(":", 1)[1]).upper()
        if key in context.names:
            return context.names[key]
        return name(context, key)

    return re.sub(r"\{([A-Za-z][A-Za-z0-9]*(?::[A-Za-z0-9]+)?)\}", replace, value)


def name(context, key):
    if key not in context.names:
        suffix = re.sub(r"[^A-Za-z0-9]", "", key) or "Vocabulary"
        context.names[key] = ("Vm" + context.run_id + suffix)[:64]
    return context.names[key]


def namespace(context, key):
    return "https://example.com/" + context.run_id + "/" + name(context, key) + "#"


def valid_content(context, key="A", version=1, marker=None):
    marker = marker if marker is not None else str(version)
    return (
        "@prefix ex: <" + namespace(context, key) + "> .\n"
        "@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n"
        "ex:Concept a skos:Concept ;\n"
        "  skos:prefLabel \"" + name(context, key) + " version " + str(marker) + "\"@en .\n"
    ).encode()


def turtle_bytes(context, key, size, marker="large"):
    base = valid_content(context, key, marker=marker)
    if size < len(base) + 3:
        raise ValueError("Requested Turtle size is too small")
    return base + b"# " + b"x" * (size - len(base) - 3) + b"\n"


def fixture(name):
    return (FIXTURES / name).read_bytes()


def response_json(response):
    try:
        return response.json()
    except Exception as exc:
        raise AssertionError("Expected a JSON response, got " + repr(response.text[:500])) from exc


def field(body, path):
    value = body
    for part in path.split("."):
        if isinstance(value, list) and part.isdigit():
            value = value[int(part)]
            continue
        if not isinstance(value, dict) or part not in value:
            raise AssertionError("Missing JSON field " + path + " in " + json.dumps(body)[:1000])
        value = value[part]
    return value


def assert_problem(response, status=None, problem_type=None, title=None):
    if status is not None:
        assert response.status_code == status, (response.status_code, response.text[:1000])
    assert response.headers.get("Content-Type", "").split(";")[0].strip() == "application/problem+json", response.headers
    body = response_json(response)
    assert body.get("status") == response.status_code, body
    if problem_type is not None:
        assert body.get("type") == problem_type, body
    if title is not None:
        assert body.get("title") == title, body
    return body


def find_issue(body, location=None, issue_name=None, detail=None):
    issues = body.get("issues", [])
    matches = []
    for issue in issues:
        if location is not None and issue.get("in") != location:
            continue
        if issue_name is not None and issue.get("name") != issue_name:
            continue
        if detail is not None and issue.get("detail") != detail:
            continue
        matches.append(issue)
    assert matches, "No matching issue in " + json.dumps(body)[:2000]
    return matches[0]


def create_vocabulary(context, key="A", description="Initial description", changelog="Initial version.", content=None, user="ga-admin"):
    vocabulary_name = name(context, key)
    content = valid_content(context, key, 1) if content is None else content
    if isinstance(content, str):
        content = render(context, content).encode()
    description = render(context, description)
    changelog = render(context, changelog)
    response = context.api.request(
        "POST",
        "/vocabularies",
        user=user,
        data={"name": vocabulary_name, "description": description, "changelog": changelog},
        files={"vocabularyFile": ("vocabulary.ttl", content, "text/turtle")},
        headers=context.headers,
    )
    assert response.status_code == 201, (response.status_code, response.text[:2000])
    body = response_json(response)
    context.uploads[(key, 1)] = content
    context.created_versions.setdefault(key, []).append(body)
    context.last_multipart["vocabularyFile"] = content
    return response


def create_version(context, key="A", description="New description", changelog="New version.", content=None, user="ga-admin"):
    vocabulary_name = name(context, key)
    version = len(context.created_versions.get(key, [])) + 1
    content = valid_content(context, key, version) if content is None else content
    if isinstance(content, str):
        content = render(context, content).encode()
    response = context.api.request(
        "POST",
        "/vocabularies/" + vocabulary_name + "/versions",
        user=user,
        data={"description": render(context, description), "changelog": render(context, changelog)},
        files={"vocabularyFile": ("vocabulary.ttl", content, "text/turtle")},
        headers=context.headers,
    )
    assert response.status_code == 201, (response.status_code, response.text[:2000])
    body = response_json(response)
    context.uploads[(key, body["version"])] = content
    context.created_versions.setdefault(key, []).append(body)
    context.last_multipart["vocabularyFile"] = content
    return response


def set_vocabulary_status(context, key, status):
    response = context.api.request(
        "PATCH",
        "/vocabularies/" + name(context, key),
        user="ga-admin",
        json={"status": status},
        headers=context.headers,
    )
    assert response.status_code == 200, (response.status_code, response.text[:1000])
    return response


def set_version_status(context, key, version, status):
    response = context.api.request(
        "PATCH",
        "/vocabularies/" + name(context, key) + "/versions/" + str(version),
        user="ga-admin",
        json={"status": status},
        headers=context.headers,
    )
    assert response.status_code == 200, (response.status_code, response.text[:1000])
    return response


def register_external(context, key="E", namespace_uri=None, aliases=None, description="External description", source_uri=None, content=None):
    external_name = name(context, key)
    namespace_uri = render(context, namespace_uri or ("https://example.com/" + context.run_id + "/external/" + key))
    aliases = [render(context, item) for item in (aliases or [])]
    data = [("name", external_name), ("namespaceUri", namespace_uri)]
    data.extend(("aliasUris", item) for item in aliases)
    if description is not None:
        data.append(("description", render(context, description)))
    if source_uri is not None:
        data.append(("sourceUri", render(context, source_uri)))
    if content is None:
        content = (
            "@prefix ex: <https://example.com/" + context.run_id + "/external-content/" + key + "#> .\n"
            "ex:subject ex:predicate ex:object .\n"
        ).encode()
    elif isinstance(content, str):
        content = render(context, content).encode()
    response = context.api.request(
        "POST",
        "/external-vocabularies",
        user="ga-admin",
        data=data,
        files={"vocabularyFile": ("external.ttl", content, "text/turtle")},
        headers=context.headers,
    )
    assert response.status_code == 201, (response.status_code, response.text[:2000])
    body = response_json(response)
    context.external[key] = {
        "body": body,
        "content": content,
        "namespace": namespace_uri,
        "aliases": aliases,
    }
    context.last_multipart["vocabularyFile"] = content
    return response


def pipe_values(context, value):
    return [render(context, item) for item in value.split("|") if item != ""]


def assert_names(response, expected):
    body = response_json(response)
    actual = [item.get("name") for item in body.get("items", [])]
    assert actual == expected, (actual, expected, body)
