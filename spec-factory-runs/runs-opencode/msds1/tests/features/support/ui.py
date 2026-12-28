import json
import os
import re
import time
from pathlib import Path
from urllib.parse import urlsplit

from playwright.sync_api import expect

from support.api_client import padded_turtle, valid_turtle


ROOT = Path(__file__).resolve().parents[2]


def sub(context, value):
    result = str(value).replace("{run}", context.run_id).replace("{contentBase}", context.client.content_base)
    for key, replacement in context.variables.items():
        result = result.replace("{" + key + "}", str(replacement))
    return result


def base_url(context):
    return os.environ.get("UI_URL", "http://localhost:4433").rstrip("/")


def url(context, path):
    path = sub(context, path)
    if path.startswith("http://") or path.startswith("https://"):
        return path
    return base_url(context) + "/" + path.lstrip("/")


def wait_until(context, check, message, timeout=None):
    deadline = time.monotonic() + (timeout or context.ui_timeout / 1000)
    last = None
    while time.monotonic() < deadline:
        try:
            last = check()
            if last:
                return last
        except Exception as error:
            last = error
        time.sleep(0.1)
    raise AssertionError(f"Timed out waiting for {message}. Last result: {last}")


def open_path(context, path):
    context.page.goto(url(context, path), wait_until="networkidle")


def sign_in(context, user):
    usernames = {
        "ga-admin": os.environ.get("ADMIN_USERNAME", "ga-admin"),
        "ga-viewer": os.environ.get("VIEWER_USERNAME", "ga-viewer"),
        "ga-norole": os.environ.get("NOROLE_USERNAME", "ga-norole"),
    }
    context.ui_user = user
    context.page.goto(url(context, "/vocabularies"), wait_until="networkidle")
    if "/protocol/openid-connect/auth" in context.page.url:
        context.page.get_by_label("Username or email").fill(usernames.get(user, user))
        context.page.get_by_label("Password", exact=True).fill(os.environ.get("TEST_PASSWORD", "Password1!"))
        context.page.get_by_role("button", name="Sign In").click()
    try:
        heading = context.page.get_by_role("heading", name="Vocabularies", exact=True)
        expect(heading).to_be_visible(timeout=20000)
        if urlsplit(context.page.url).path != "/vocabularies":
            open_path(context, "/vocabularies")
        expect(heading).to_be_visible(timeout=context.ui_timeout)
    except AssertionError as error:
        body = context.page.locator("body").inner_text()[:1000]
        raise AssertionError(f"Login did not reach the list. URL: {context.page.url}. Body: {body}") from error


def field(context, label):
    label = sub(context, label)
    role = "button" if label == "Vocabulary file" else "textbox"
    return context.page.get_by_role(role, name=label, exact=True)


def button(context, name):
    return context.page.get_by_role("button", name=sub(context, name), exact=True)


def row(context, name):
    name = sub(context, name)
    return context.page.get_by_role("row").filter(has_text=re.escape(name)).first


def version_row(context, name, version):
    link = context.page.get_by_role("link", name=str(version), exact=True)
    return context.page.get_by_role("row").filter(has=link).first


def table_names(context):
    table = context.page.get_by_role("table").first
    rows = table.get_by_role("row").all()
    values = []
    for item in rows[1:]:
        cells = item.get_by_role("cell").all()
        if cells:
            values.append(cells[0].inner_text().strip())
    return values


def wait_for_names(context, expected):
    expected = [sub(context, item) for item in expected]
    wait_until(context, lambda: table_names(context) == expected, f"table names {expected}", 15)


def choose_row_action(context, name, action):
    button(context, f"Actions for {name}").click()
    context.page.get_by_role("menuitem", name=sub(context, action), exact=True).click()


def choose_version_action(context, version, action):
    button(context, f"Actions for version {version}").click()
    context.page.get_by_role("menuitem", name=sub(context, action), exact=True).click()


def upload(context, content, filename="vocabulary.ttl"):
    field(context, "Vocabulary file").set_input_files({
        "name": filename,
        "mimeType": "text/turtle",
        "buffer": content,
    })


def upload_valid(context):
    content = valid_turtle(context.run_id + str(time.time_ns()))
    context.variables["uiUploadContent"] = content.decode()
    upload(context, content)


def upload_request_file(context):
    context.variables["uiUploadContent"] = context.request_file.decode()
    upload(context, context.request_file)


def upload_size(context, size):
    content = padded_turtle(valid_turtle(context.run_id), size)
    context.variables["uiUploadContent"] = content.decode()
    upload(context, content, "large.ttl")


def fill_form(context, name=None, description=None, changelog=None):
    if name is not None:
        field(context, "Name").fill(sub(context, name))
    if description is not None:
        field(context, "Description").fill(sub(context, description))
    if changelog is not None:
        field(context, "Change log").fill(sub(context, changelog))


def api_path(context, path):
    prefix = urlsplit(context.client.base_url).path.rstrip("/")
    return prefix + "/" + sub(context, path).lstrip("/")


def stub_api(context, method, path, status, body, content_type):
    method = method.upper()
    expected_path = api_path(context, path)
    body = sub(context, body)

    def handler(route):
        request = route.request
        if request.method == method and urlsplit(request.url).path == expected_path:
            context.ui_stub_hits.append({"method": method, "path": expected_path})
            route.fulfill(status=status, content_type=content_type, body=body)
        else:
            route.continue_()

    context.page.route("**/v1/**", handler)


def stub_problem(context, method, path, status, detail):
    types = {
        400: "urn:problem-type:belgif:badRequest",
        404: "urn:problem-type:belgif:resourceNotFound",
        500: "urn:problem-type:belgif:internalServerError",
        503: "urn:problem-type:belgif:serviceUnavailable",
    }
    titles = {400: "Bad Request", 404: "Not Found", 500: "Internal Server Error", 503: "Service Unavailable"}
    body = json.dumps({"type": types[status], "title": titles[status], "status": status, "detail": sub(context, detail), "issues": []})
    stub_api(context, method, path, status, body, "application/problem+json")


def download_row(context, name, action):
    button(context, f"Actions for {name}").click()
    with context.page.expect_download(timeout=context.ui_timeout) as info:
        context.page.get_by_role("menuitem", name=sub(context, action), exact=True).click()
    save_download(context, info.value)


def download_version(context, version):
    region = context.page.get_by_role("region", name=f"Version {version}", exact=True)
    with context.page.expect_download(timeout=context.ui_timeout) as info:
        region.get_by_role("button", name="Download", exact=True).click()
    save_download(context, info.value)


def save_download(context, download):
    path = download.path()
    context.ui_download = {
        "name": download.suggested_filename,
        "content": Path(path).read_bytes(),
    }


def api_history_total(context, name):
    name = sub(context, name)
    response = context.client.request("GET", f"/vocabularies/{name}/versions?pageSize=100", user="ga-admin")
    assert response.status_code == 200, response.text
    return response.json()["total"]


def api_vocabulary_status(context, name):
    name = sub(context, name)
    response = context.client.request("GET", f"/vocabularies/{name}", user="ga-admin")
    assert response.status_code == 200, response.text
    return response.json()["status"]


def axe_check(context):
    script = ROOT / "node_modules" / "axe-core" / "axe.min.js"
    context.page.add_script_tag(content=script.read_text())
    result = context.page.evaluate("""async () => {
        return await axe.run(document, {
            runOnly: {type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']}
        });
    }""")
    violations = [
        {
            "id": item["id"],
            "impact": item.get("impact"),
            "description": item["description"],
            "help": item["help"],
            "helpUrl": item["helpUrl"],
            "nodes": [
                {"target": node["target"], "failureSummary": node["failureSummary"]}
                for node in item["nodes"]
            ],
        }
        for item in result["violations"]
    ]
    report = {
        "scenario": context.scenario.name,
        "url": context.page.url,
        "standard": "WCAG 2.1 AA",
        "violations": violations,
    }
    directory = ROOT / "reports" / "axe"
    directory.mkdir(parents=True, exist_ok=True)
    filename = re.sub(r"[^A-Za-z0-9_.-]+", "-", context.scenario.name).strip("-") + ".json"
    (directory / filename).write_text(json.dumps(report, indent=2) + "\n")
    context.axe_reports.append(report)
    assert not violations, json.dumps(violations, indent=2)
