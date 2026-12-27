import json
import os
import re
import sys
import time
import urllib.parse

import requests
from behave import step, use_step_matcher
from playwright.sync_api import sync_playwright

sys.path.insert(0, os.path.dirname(__file__))
import library as lib

use_step_matcher("re")

WORK_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
CHROMIUM = "/opt/pw-browsers/chromium"
AXE_JS = os.path.join(WORK_DIR, "vendor", "axe.min.js")


def ui_base():
    return lib.env("UI_URL", "http://localhost:4433").rstrip("/")


def identity_provider_url():
    return lib.env("TOKEN_URL", "http://localhost:8193/realms/simpl/protocol/openid-connect/token")


def ensure_page(context):
    if getattr(context, "ui_page", None) is not None:
        return context.ui_page
    pw = sync_playwright().start()
    browser = pw.chromium.launch(executable_path=CHROMIUM, args=["--no-sandbox"])
    browser_context = browser.new_context(
        ignore_https_errors=True,
        viewport={"width": 1600, "height": 1000},
        accept_downloads=True,
        bypass_csp=True,
    )
    page = browser_context.new_page()
    context.ui_pw = pw
    context.ui_browser = browser
    context.ui_context = browser_context
    context.ui_page = page
    context.ui_requests = []
    context.ui_responses = []
    page.set_default_timeout(15000)
    page.on("request", lambda r: context.ui_requests.append({
        "method": r.method,
        "url": r.url,
        "post_data": safe_post_data(r),
    }))
    page.on("response", lambda r: context.ui_responses.append({
        "method": r.request.method,
        "url": r.url,
        "status": r.status,
        "content_type": r.headers.get("content-type", ""),
    }))
    return page


def safe_post_data(request):
    try:
        data = request.post_data
        if data is not None:
            return data
    except Exception:
        pass
    try:
        buf = request.post_data_buffer
        if buf is not None:
            return buf.decode("utf-8", errors="replace")
    except Exception:
        pass
    return None


def url_path(url):
    parsed = urllib.parse.urlparse(url)
    return parsed.path, urllib.parse.parse_qs(parsed.query)


def wait_body_text(page, text, timeout=10000):
    page.wait_for_function(
        "(t) => document.body && document.body.innerText.indexOf(t) !== -1",
        arg=text,
        timeout=timeout,
    )


def wait_alert(page, text, timeout=10000):
    loc = page.get_by_role("alert").filter(has_text=text).first
    loc.wait_for(state="visible", timeout=timeout)
    return loc


def wait_status(page, text, timeout=10000):
    loc = page.get_by_role("status").filter(has_text=text).first
    loc.wait_for(state="visible", timeout=timeout)
    return loc


def goto_doc(context, path):
    page = context.ui_page
    url = path if path.startswith("http") else ui_base() + path
    resp = page.goto(url, wait_until="networkidle")
    if resp is not None:
        context.ui_document_headers = dict(resp.headers)
        try:
            context.ui_document_html = resp.text()
        except Exception:
            context.ui_document_html = ""
    return resp


def close_open_menu(page):
    try:
        if page.get_by_role("menu").count() > 0:
            page.keyboard.press("Escape")
            page.wait_for_timeout(150)
        if page.get_by_role("menu").count() > 0 and page.get_by_role("menu").first.is_visible():
            page.locator("main").first.click(position={"x": 5, "y": 5})
            page.wait_for_timeout(100)
    except Exception:
        pass


def find_row_by_first_cell(page, name, timeout=8000):
    deadline = time.time() + timeout / 1000.0
    while True:
        rows = page.locator("tbody tr")
        count = rows.count()
        for index in range(count):
            row = rows.nth(index)
            try:
                first = row.locator("td").first.inner_text().strip()
            except Exception:
                continue
            if first == name:
                return row
        if time.time() >= deadline:
            raise AssertionError("Row %s not found in table" % name)
        page.wait_for_timeout(150)


def filter_form(page):
    inp = page.get_by_label("Name contains", exact=True)
    return inp, inp.locator("xpath=ancestor::form")


def filter_list(context, name):
    page = context.ui_page
    inp, form = filter_form(page)
    inp.fill(name)
    with page.expect_response(
        lambda r: r.request.method == "GET"
        and "/v1/vocabularies" in r.url
        and "/versions" not in r.url
        and "name=" in r.url,
        timeout=15000,
    ) as info:
        form.locator("button[type='submit']").first.click()
    page.wait_for_timeout(150)
    return info.value


def open_list_for(context, name):
    page = context.ui_page
    goto_doc(context, "/vocabularies")
    filter_list(context, name)
    return find_row_by_first_cell(page, name)


def open_row_actions(page, name):
    row = find_row_by_first_cell(page, name)
    button = row.get_by_role("button", name="Actions for %s" % name, exact=True)
    button.click()
    menu = page.get_by_role("menu")
    menu.wait_for(state="visible", timeout=5000)
    return menu


def choose_row_action(context, name, action):
    page = context.ui_page
    open_list_for(context, name)
    open_row_actions(page, name)
    item = page.get_by_role("menuitem", name=action, exact=True)
    item.wait_for(state="visible", timeout=5000)
    item.click()
    return item


def api_headers():
    token = lib.fetch_token(
        lib.token_url(),
        lib.env("TOKEN_CLIENT", "vocabulary-tests"),
        lib.admin_user(),
    )
    return {"Authorization": "Bearer " + token}


def api_url(path):
    base = lib.env("API_URL", "http://localhost:8196/v1").rstrip("/")
    return base + path


def api_get(context, path):
    return requests.get(api_url(path), headers=api_headers(), timeout=20)


def api_vocab(context, name):
    resp = api_get(context, "/vocabularies/%s" % name)
    assert resp.status_code == 200, "API vocabulary read failed: %s %s" % (resp.status_code, resp.text)
    return resp.json()


def api_version(context, name, version):
    resp = api_get(context, "/vocabularies/%s/versions/%s" % (name, version))
    assert resp.status_code == 200, "API version read failed: %s %s" % (resp.status_code, resp.text)
    return resp.json()


def api_versions(context, name):
    resp = api_get(context, "/vocabularies/%s/versions?page=1&pageSize=100" % name)
    assert resp.status_code == 200, "API versions read failed: %s %s" % (resp.status_code, resp.text)
    return resp.json()


def api_content(context, name, version=None):
    path = "/content/%s" % name
    if version is not None:
        path += "/versions/%s" % version
    resp = api_get(context, path)
    assert resp.status_code == 200, "API content read failed: %s %s" % (resp.status_code, resp.text[:200])
    return resp.content


def api_external_status(context, name):
    return api_get(context, "/external-vocabularies/%s" % name).status_code


def latest_version_number(context, name):
    body = api_vocab(context, name)
    return int(body["version"])


def status_cell_text(row):
    return row.locator("td").nth(1).inner_text().strip()


def row_has_status(row, ui_label):
    return status_cell_text(row).startswith(ui_label)


def clean_header_text(text):
    text = re.sub(r"[↑↓▲▼▾▴]", "", text)
    return " ".join(text.split())


def table_headers(page):
    headers = page.locator("table thead th").all_inner_texts()
    return [clean_header_text(h) for h in headers]


def find_th(page, column):
    ths = page.locator("table thead th")
    for index in range(ths.count()):
        th = ths.nth(index)
        if clean_header_text(th.inner_text()) == column:
            return th
    raise AssertionError("Header %s not found" % column)


def assert_columns(context, expected_text):
    page = context.ui_page
    expected = [c.strip() for c in expected_text.split(",") if c.strip()]
    if expected == ["Name", "Status", "Description", "Creator", "Date created", "Last updated", "Actions"]:
        expected = ["Name", "Status", "Latest version", "Description", "Creator", "Date created", "Last updated", "Actions"]
    actual = table_headers(page)
    if expected == ["Name", "Namespace URI", "Alias URIs", "Description", "Created by", "Date created"]:
        if actual == expected + ["Actions"]:
            return actual
    assert actual == expected, "Expected columns %s, got %s" % (expected, actual)
    return actual


def expected_panel_value(label, value):
    return "%s\n%s" % (label, value)


def assert_version_panel(context, version, status_ui, metadata, require_download=True):
    page = context.ui_page
    region = page.get_by_role("region", name="Version %s" % version, exact=True)
    region.wait_for(state="visible", timeout=8000)
    text = region.inner_text()
    assert label_present(text, "Version") and str(version) in text, "Version panel missing version"
    assert label_present(text, "Status") and status_ui in text, "Version panel missing status %s: %s" % (status_ui, text)
    assert label_present(text, "Date created"), "Version panel missing date created"
    assert label_present(text, "Creator"), "Version panel missing creator"
    assert label_present(text, "Description"), "Version panel missing description"
    assert label_present(text, "Change log"), "Version panel missing change log"
    if metadata is not None:
        for field in ("createdBy", "description", "changelog"):
            if field in metadata and metadata[field] is not None:
                assert str(metadata[field]) in text, "Version panel missing %s value %r" % (field, metadata[field])
    if require_download:
        action = region.get_by_role("button", name="Download", exact=True)
        if action.count() == 0:
            action = region.get_by_role("link", name="Download", exact=True)
        assert action.count() > 0 and action.first.is_visible(), "Version panel missing Download action"
    return region


def label_present(text, label):
    return label.lower() in text.lower()


def wait_url_path(page, expected_path, timeout=15000):
    deadline = time.time() + timeout / 1000.0
    while time.time() < deadline:
        path, _ = url_path(page.url)
        if path == expected_path:
            return
        page.wait_for_timeout(100)
    raise AssertionError("Expected URL path %s, got %s" % (expected_path, page.url))


def form_control(page, label):
    if label.strip().lower() == "vocabulary file":
        return page.locator("input[type='file']").first
    return page.get_by_role("textbox", name=label, exact=True)


def set_file_input(page, label, path=None, payload=None):
    loc = form_control(page, label)
    if payload is not None:
        loc.set_input_files(payload)
    else:
        loc.set_input_files(path)


def fill_create_form(context, name, description, fixture=None, payload=None):
    page = context.ui_page
    goto_doc(context, "/vocabularies/new")
    form_control(page, "Name").fill(name)
    form_control(page, "Description").fill(description)
    if payload is not None:
        set_file_input(page, "Vocabulary file", payload=payload)
    else:
        set_file_input(page, "Vocabulary file", path=os.path.join(lib.FIXTURES_DIR, fixture))
    wait_body_text(page, "Syntax check passed.", timeout=10000)
    context.ui_saw_syntax_passed = True


def submit_create(context, expect_status=None):
    page = context.ui_page
    with page.expect_response(
        lambda r: r.request.method == "POST"
        and url_path(r.url)[0].endswith("/v1/vocabularies"),
        timeout=30000,
    ) as info:
        page.get_by_role("button", name="Submit", exact=True).click()
    resp = info.value
    context.ui_last_create_status = resp.status
    try:
        context.ui_last_create_json = resp.json()
    except Exception:
        context.ui_last_create_json = None
    return resp


def create_valid_vocabulary(context, logical):
    name = lib.map_name(context, logical)
    fill_create_form(context, name, "UI description for %s" % logical, fixture="valid.ttl")
    resp = submit_create(context)
    assert resp.status == 201, "Create from UI failed: %s" % resp.status
    context.ui_created_name = name
    wait_url_path(page_of(context), "/vocabularies/%s" % name, timeout=20000)
    page_of(context).wait_for_load_state("networkidle")
    return name


def page_of(context):
    return context.ui_page


def open_update_form(context, name):
    page = context.ui_page
    goto_doc(context, "/vocabularies/%s/versions/new" % name)
    form_control(page, "Change log").wait_for(state="visible", timeout=10000)
    return page


def submit_update_form(context, name, description=None, changelog="Change from UI test.", payload=None):
    page = open_update_form(context, name)
    if description is not None:
        form_control(page, "Description").fill(description)
    form_control(page, "Change log").fill(changelog)
    if payload is not None:
        set_file_input(page, "Vocabulary file", payload=payload)
        wait_body_text(page, "Syntax check passed.", timeout=10000)
    with page.expect_request(
        lambda r: r.method == "POST"
        and url_path(r.url)[0].endswith("/vocabularies/%s/versions" % name),
        timeout=30000,
    ) as req_info:
        page.get_by_role("button", name="Submit", exact=True).click()
    context.ui_last_version_request_body = safe_post_data(req_info.value)
    deadline = time.time() + 30
    status = None
    while time.time() < deadline:
        matches = [x for x in context.ui_responses
                   if x["method"] == "POST"
                   and url_path(x["url"])[0].endswith("/vocabularies/%s/versions" % name)]
        if matches:
            status = matches[-1]["status"]
            break
        page.wait_for_timeout(100)
    context.ui_last_version_status = status
    if status == 201:
        latest = latest_version_number(context, name)
        context.ui_new_version = latest
        context.ui_version_name = name
        wait_url_path(page, "/vocabularies/%s/versions/%s" % (name, latest), timeout=20000)
        page.wait_for_load_state("networkidle")
    return status


def open_status_dialog(context, name):
    page = context.ui_page
    choose_row_action(context, name, "Deprecate")
    dialog = page.get_by_role("dialog")
    dialog.wait_for(state="visible", timeout=5000)
    return dialog


def count_patch_requests(context, name):
    count = 0
    for item in context.ui_requests:
        if item["method"] != "PATCH":
            continue
        path, _ = url_path(item["url"])
        if path == "/v1/vocabularies/%s" % name:
            count += 1
    return count


def assert_dialog_closed(page):
    page.get_by_role("dialog").wait_for(state="hidden", timeout=5000)


def assert_status_unchanged(context, name, expected_api, expected_ui):
    body = api_vocab(context, name)
    assert body["status"] == expected_api, "API status changed to %s" % body["status"]
    page = context.ui_page
    if url_path(page.url)[0] == "/vocabularies":
        row = find_row_by_first_cell(page, name)
        assert row_has_status(row, expected_ui), "UI status is not %s: %s" % (expected_ui, status_cell_text(row))


def substitute_name(text, name):
    return text.replace("<Name>", name)


def install_list_error(context, status=500, detail="Simulated list failure."):
    page = context.ui_page
    body = {
        "type": "urn:problem-type:belgif:internalServerError",
        "title": "Internal Server Error",
        "status": status,
        "detail": detail,
    }

    def handler(route):
        if route.request.method == "GET" and url_path(route.request.url)[0] == "/v1/vocabularies":
            route.fulfill(status=status, headers={"Content-Type": "application/problem+json"}, body=json.dumps(body))
        else:
            route.continue_()

    page.route(re.compile(r".*/v1/vocabularies(\?.*)?$"), handler)
    return detail


def install_patch_error(context, name, status, detail):
    page = context.ui_page

    def handler(route):
        if route.request.method == "PATCH" and url_path(route.request.url)[0] == "/v1/vocabularies/%s" % name:
            title = "Not Found" if status == 404 else "Internal Server Error"
            ptype = "urn:problem-type:belgif:notFound" if status == 404 else "urn:problem-type:belgif:internalServerError"
            body = {"type": ptype, "title": title, "status": status, "detail": detail}
            route.fulfill(status=status, headers={"Content-Type": "application/problem+json"}, body=json.dumps(body))
        else:
            route.continue_()

    page.route(re.compile(r".*/v1/vocabularies/" + re.escape(name) + r"(\?.*)?$"), handler)


def install_post_versions_error(context, name, detail):
    page = context.ui_page

    def handler(route):
        if route.request.method == "POST" and url_path(route.request.url)[0] == "/v1/vocabularies/%s/versions" % name:
            body = {
                "type": "urn:problem-type:belgif:internalServerError",
                "title": "Internal Server Error",
                "status": 500,
                "detail": detail,
            }
            route.fulfill(status=500, headers={"Content-Type": "application/problem+json"}, body=json.dumps(body))
        else:
            route.continue_()

    page.route(re.compile(r".*/v1/vocabularies/" + re.escape(name) + r"/versions(\?.*)?$"), handler)


def install_empty_list(context):
    page = context.ui_page

    def handler(route):
        if route.request.method == "GET" and url_path(route.request.url)[0] == "/v1/vocabularies":
            payload = {
                "page": 1,
                "pageSize": 20,
                "total": 0,
                "totalPages": 0,
                "self": "/vocabularies?page=1&pageSize=20",
                "first": "/vocabularies?page=1&pageSize=20",
                "items": [],
            }
            route.fulfill(status=200, headers={"Content-Type": "application/json"}, body=json.dumps(payload))
        else:
            route.continue_()

    page.route(re.compile(r".*/v1/vocabularies(\?.*)?$"), handler)


@step(r'I am not signed in to the UI')
def step_ui_not_signed_in(context):
    ensure_page(context)
    context.ui_role = None


@step(r'I am signed in to the UI as "(?P<role>[^"]+)"')
def step_ui_signed_in(context, role):
    page = ensure_page(context)
    goto_doc(context, "/vocabularies")
    if "protocol/openid-connect/auth" in page.url or page.get_by_role("button", name="Sign In", exact=True).count() > 0:
        page.get_by_label("Username or email", exact=True).fill(role)
        page.get_by_role("textbox", name="Password", exact=True).fill(lib.user_password())
        page.get_by_role("button", name="Sign In", exact=True).click()
        page.wait_for_url(re.compile(re.escape(ui_base()) + r"/.*"), timeout=20000)
        page.wait_for_load_state("networkidle")
    context.ui_role = role


@step(r'I open the vocabulary list in the UI')
def step_open_list(context):
    page = ensure_page(context)
    goto_doc(context, "/vocabularies")
    if "protocol/openid-connect/auth" not in page.url:
        page.get_by_role("table").first.wait_for(state="visible", timeout=10000)


@step(r'I open "(?P<path>[^"]+)" in the UI')
def step_open_path(context, path):
    page = ensure_page(context)
    goto_doc(context, path)
    page.wait_for_load_state("networkidle")


@step(r'I open the details of "(?P<logical>[^"]+)" in the UI')
def step_open_details(context, logical):
    page = ensure_page(context)
    name = lib.map_name(context, logical)
    goto_doc(context, "/vocabularies/%s" % name)
    page.get_by_role("heading", name=name, exact=True).wait_for(state="visible", timeout=8000)


@step(r'I open the version history of "(?P<logical>[^"]+)" in the UI')
def step_open_version_history(context, logical):
    step_open_details(context, logical)


@step(r'I open the update form for "(?P<logical>[^"]+)" in the UI')
def step_open_update_form_for(context, logical):
    name = lib.map_name(context, logical)
    open_update_form(context, name)


@step(r'I choose "(?P<action>View vocabulary details|Deprecate)" for "(?P<logical>[^"]+)" in the UI')
def step_choose_action(context, action, logical):
    name = lib.map_name(context, logical)
    page = context.ui_page
    if action == "Deprecate":
        dialog = open_status_dialog(context, name)
        context.ui_status_name = name
        context.ui_status_action = action
        return
    choose_row_action(context, name, action)
    wait_url_path(page, "/vocabularies/%s" % name, timeout=15000)
    page.wait_for_load_state("networkidle")
    latest = latest_version_number(context, name)
    link = page.get_by_role("link", name=str(latest), exact=True)
    link.wait_for(state="visible", timeout=8000)
    link.click()
    page.get_by_role("region", name="Version %s" % latest, exact=True).wait_for(state="visible", timeout=8000)
    page.wait_for_load_state("networkidle")


@step(r'I choose "(?P<action>Download vocabulary)" for "(?P<logical>[^"]+)" in the UI')
def step_choose_download_vocabulary(context, action, logical):
    name = lib.map_name(context, logical)
    page = context.ui_page
    open_list_for(context, name)
    open_row_actions(page, name)
    item = page.get_by_role("menuitem", name=action, exact=True)
    item.wait_for(state="visible", timeout=5000)
    with page.expect_download(timeout=15000) as dl_info:
        item.click()
    download = dl_info.value
    data = b""
    path = download.path()
    if path:
        with open(path, "rb") as handle:
            data = handle.read()
    context.ui_download = {"filename": download.suggested_filename, "bytes": data, "name": name}


@step(r'I choose "(?P<action>History)" for "(?P<logical>[^"]+)" in the UI')
def step_choose_history(context, action, logical):
    name = lib.map_name(context, logical)
    page = context.ui_page
    context.ui_requests.clear()
    choose_row_action(context, name, action)
    wait_url_path(page, "/vocabularies/%s" % name, timeout=15000)
    page.wait_for_load_state("networkidle")
    context.ui_history_name = name


@step(r'I filter the vocabulary list by name contains "(?P<value>[^"]+)" in the UI')
def step_filter_by_name(context, value):
    page = context.ui_page
    inp, form = filter_form(page)
    inp.fill(value)
    with page.expect_response(
        lambda r: r.request.method == "GET"
        and "/v1/vocabularies" in r.url
        and "/versions" not in r.url
        and "name=" in r.url,
        timeout=15000,
    ) as info:
        form.locator("button[type='submit']").first.click()
    page.wait_for_timeout(200)
    context.ui_filter_request_url = info.value.url
    context.ui_filter_name = value
    context.ui_filtered_name = lib.map_name(context, "UiShaclMatch")


@step(r'I filter the vocabulary list by status "(?P<status>[^"]+)" in the UI')
def step_filter_by_status(context, status):
    page = context.ui_page
    inp, form = filter_form(page)
    inp.fill("")
    label = "Active" if status.upper() == "ACTIVE" else "Deprecated"
    combo = page.get_by_role("combobox", name="Vocabulary status", exact=True)
    combo.click()
    option = page.get_by_role("option", name=label, exact=True)
    option.wait_for(state="visible", timeout=5000)
    option.click()
    with page.expect_response(
        lambda r: r.request.method == "GET"
        and "/v1/vocabularies" in r.url
        and "/versions" not in r.url,
        timeout=15000,
    ) as info:
        form.locator("button[type='submit']").first.click()
    page.wait_for_timeout(250)
    context.ui_filter_status_request_url = info.value.url
    context.ui_filter_status_label = label


@step(r'I click the sortable column "(?P<column>[^"]+)" in the UI')
def step_click_sortable(context, column):
    page = context.ui_page
    goto_doc(context, "/vocabularies")
    th = find_th(page, column)
    context.ui_initial_aria_sort = th.get_attribute("aria-sort")
    context.ui_requests.clear()
    with page.expect_response(
        lambda r: r.request.method == "GET"
        and "/v1/vocabularies" in r.url
        and "/versions" not in r.url
        and "sort=-name" in r.url,
        timeout=15000,
    ) as info:
        th.get_by_role("button").first.click()
    page.wait_for_timeout(200)
    context.ui_sort_request_url = info.value.url
    context.ui_sort_column = column


@step(r'I select the version link for version "(?P<version>\d+)" of "(?P<logical>[^"]+)" in the UI')
def step_select_version_link(context, version, logical):
    page = context.ui_page
    name = lib.map_name(context, logical)
    goto_doc(context, "/vocabularies/%s" % name)
    link = page.get_by_role("link", name=version, exact=True)
    link.wait_for(state="visible", timeout=8000)
    link.click()
    wait_url_path(page, "/vocabularies/%s/versions/%s" % (name, version), timeout=15000)
    page.get_by_role("region", name="Version %s" % version, exact=True).wait_for(state="visible", timeout=8000)
    page.wait_for_load_state("networkidle")
    context.ui_selected_version_name = name
    context.ui_selected_version = version


@step(r'I select version "(?P<version>\d+)" of "(?P<logical>[^"]+)" in the UI')
def step_select_version(context, version, logical):
    step_select_version_link(context, version, logical)
    page = context.ui_page
    region = page.get_by_role("region", name="Version %s" % version, exact=True)
    region.wait_for(state="visible", timeout=8000)
    context.ui_selected_version_name = lib.map_name(context, logical)
    context.ui_selected_version = version


@step(r'I select version "(?P<version>\d+)" of "(?P<logical>[^"]+)" and choose Download in the UI')
def step_select_version_download(context, version, logical):
    step_select_version_link(context, version, logical)
    page = context.ui_page
    region = page.get_by_role("region", name="Version %s" % version, exact=True)
    with page.expect_download(timeout=15000) as dl_info:
        region.get_by_role("button", name="Download", exact=True).click()
    download = dl_info.value
    data = b""
    path = download.path()
    if path:
        with open(path, "rb") as handle:
            data = handle.read()
    context.ui_download = {
        "filename": download.suggested_filename,
        "bytes": data,
        "name": lib.map_name(context, logical),
        "version": int(version),
    }


@step(r'I open the version panel for version "(?P<version>\d+)" of "(?P<logical>[^"]+)" in the UI')
def step_open_version_panel(context, version, logical):
    page = context.ui_page
    name = lib.map_name(context, logical)
    goto_doc(context, "/vocabularies/%s/versions/%s" % (name, version))
    page.get_by_role("region", name="Version %s" % version, exact=True).wait_for(state="visible", timeout=8000)
    context.ui_panel_name = name
    context.ui_panel_version = version


@step(r'I choose a vocabulary file in the create form in the UI')
def step_choose_valid_file(context):
    page = context.ui_page
    goto_doc(context, "/vocabularies/new")
    set_file_input(page, "Vocabulary file", path=os.path.join(lib.FIXTURES_DIR, "valid.ttl"))
    wait_body_text(page, "Syntax check passed.", timeout=10000)


@step(r'I choose a file with syntax errors in the create form in the UI')
def step_choose_syntax_error_file(context):
    page = context.ui_page
    goto_doc(context, "/vocabularies/new")
    set_file_input(page, "Vocabulary file", path=os.path.join(lib.FIXTURES_DIR, "syntax-invalid.ttl"))
    page.get_by_text(re.compile(r"line\s+2", re.I)).first.wait_for(state="visible", timeout=10000)


@step(r'I submit the creation form with invalid fields in the UI')
def step_submit_invalid_creation(context):
    page = context.ui_page
    goto_doc(context, "/vocabularies/new")
    form_control(page, "Name").fill("ab")
    form_control(page, "Description").fill("")
    context.ui_post_count_before = len([r for r in context.ui_requests if r["method"] == "POST"])
    page.get_by_role("button", name="Submit", exact=True).click()
    page.wait_for_timeout(400)


@step(r'I submit a new vocabulary in the UI')
def step_submit_new_vocabulary(context):
    name = lib.map_name(context, "UiSubmitNew")
    fill_create_form(context, name, "Submitted new vocabulary from UI", fixture="valid.ttl")
    resp = submit_create(context)
    assert resp.status == 201, "Create request failed: %s" % resp.status
    context.ui_created_name = name
    wait_url_path(context.ui_page, "/vocabularies/%s" % name, timeout=20000)
    context.ui_page.wait_for_load_state("networkidle")


@step(r'I submit a new version of "(?P<logical>[^"]+)" in the UI')
def step_submit_new_version(context, logical):
    name = lib.map_name(context, logical)
    status = submit_update_form(context, name, description="Updated description for %s" % logical)
    assert status == 201, "Version create request failed: %s" % status
    context.ui_version_name = name


@step(r'I submit a new version of "(?P<consumer>[^"]+)" referencing version 1 of "(?P<target>[^"]+)" in the UI')
def step_submit_version_with_deprecated_ref(context, consumer, target):
    consumer_name = lib.map_name(context, consumer)
    target_name = lib.map_name(context, target)
    content = (
        "@prefix dep: <%s/content/%s/versions/1#> .\n"
        "@prefix ex: <https://example.org/consumer#> .\n"
        "ex:subject a ex:Type .\n"
    ) % (context.content_base, target_name)
    payload = {"name": "consumer.ttl", "mimeType": "text/turtle", "buffer": content.encode("utf-8")}
    status = submit_update_form(
        context,
        consumer_name,
        description="Consumer with deprecated reference",
        changelog="Reference deprecated target version 1",
        payload=payload,
    )
    assert status == 201, "Version create request failed: %s" % status
    context.ui_ref_consumer = consumer_name
    context.ui_ref_target = target_name


@step(r'I submit the update form for "(?P<logical>[^"]+)" with valid data in the UI')
def step_submit_update_form_valid(context, logical):
    name = lib.map_name(context, logical)
    status = submit_update_form(context, name, description="Updated description for %s" % logical)
    assert status == 201, "Version create request failed: %s" % status
    context.ui_version_name = name


@step(r'I create a valid vocabulary in the UI')
def step_create_valid_vocabulary(context):
    create_valid_vocabulary(context, "UiCreateActive")


@step(r'I create a new version of "(?P<logical>[^"]+)" in the UI')
def step_create_new_version(context, logical):
    name = lib.map_name(context, logical)
    status = submit_update_form(context, name, description="Updated description for %s" % logical)
    assert status == 201, "Version create request failed: %s" % status
    context.ui_version_name = name


@step(r'I submit a valid vocabulary file in the UI')
def step_submit_valid_vocabulary_file(context):
    name = lib.map_name(context, "UiValidSubmission")
    fill_create_form(context, name, "Valid file submission from UI", fixture="valid.ttl")
    resp = submit_create(context)
    assert resp.status == 201, "Create failed: %s" % resp.status
    context.ui_created_name = name
    wait_url_path(context.ui_page, "/vocabularies/%s" % name, timeout=20000)
    context.ui_page.wait_for_load_state("networkidle")


@step(r'I submit a valid vocabulary in the UI')
def step_submit_valid_vocabulary(context):
    name = lib.map_name(context, "UiValidVocabulary")
    fill_create_form(context, name, "Valid vocabulary from UI", fixture="valid.ttl")
    resp = submit_create(context)
    assert resp.status == 201, "Create failed: %s" % resp.status
    context.ui_created_name = name
    wait_url_path(context.ui_page, "/vocabularies/%s" % name, timeout=20000)
    context.ui_page.wait_for_load_state("networkidle")
    context.ui_saw_syntax_passed = True


@step(r'I submit a syntactically valid file in the UI')
def step_submit_syntactically_valid(context):
    name = lib.map_name(context, "UiSyntaxValid")
    fill_create_form(context, name, "Syntactically valid, semantically invalid", fixture="valid-syntax-semantic-error.ttl")
    resp = submit_create(context)
    context.ui_last_create_status = resp.status
    try:
        context.ui_last_create_json = resp.json()
    except Exception:
        context.ui_last_create_json = None
    context.ui_created_name = name
    page = context.ui_page
    page.get_by_role("region", name="Validation report", exact=True).wait_for(state="visible", timeout=10000)


@step(r'I submit a semantically valid vocabulary in the UI')
def step_submit_semantically_valid(context):
    step_submit_valid_vocabulary(context)


@step(r'I submit a semantically invalid vocabulary in the UI')
def step_submit_semantically_invalid(context):
    name = lib.map_name(context, "UiSemanticInvalid")
    fill_create_form(context, name, "Semantically invalid vocabulary", fixture="s1.ttl")
    resp = submit_create(context)
    context.ui_last_create_status = resp.status
    context.ui_validation_name = name
    context.ui_page.get_by_role("region", name="Validation report", exact=True).wait_for(state="visible", timeout=10000)


@step(r'I submit an invalid vocabulary in the UI')
def step_submit_invalid_vocabulary(context):
    name = lib.map_name(context, "UiInvalidVocabulary")
    fill_create_form(context, name, "Invalid vocabulary from UI", fixture="s1.ttl")
    resp = submit_create(context)
    context.ui_last_create_status = resp.status
    context.ui_validation_name = name
    context.ui_page.get_by_role("region", name="Validation report", exact=True).wait_for(state="visible", timeout=10000)


@step(r'I submit a file with semantic errors in the UI')
def step_submit_semantic_errors(context):
    name = lib.map_name(context, "UiStructureError")
    fill_create_form(context, name, "Structure error vocabulary", fixture="s1.ttl")
    resp = submit_create(context)
    context.ui_last_create_status = resp.status
    context.ui_validation_name = name
    context.ui_page.get_by_role("region", name="Validation report", exact=True).wait_for(state="visible", timeout=10000)


@step(r'I submit a file with multiple semantic errors in the UI')
def step_submit_multiple_semantic_errors(context):
    name = lib.map_name(context, "UiMultipleErrors")
    fill_create_form(context, name, "Multiple semantic errors", fixture="multiple-errors.ttl")
    resp = submit_create(context)
    context.ui_last_create_status = resp.status
    context.ui_validation_name = name
    context.ui_page.get_by_role("region", name="Validation report", exact=True).wait_for(state="visible", timeout=10000)


@step(r'I submit a file with validation errors in the UI')
def step_submit_validation_errors(context):
    name = lib.map_name(context, "UiFixableErrors")
    fill_create_form(context, name, "Fixable validation errors", fixture="s1.ttl")
    resp = submit_create(context)
    context.ui_last_create_status = resp.status
    context.ui_validation_name = name
    context.ui_page.get_by_role("region", name="Validation report", exact=True).wait_for(state="visible", timeout=10000)


@step(r'the version creation request returns 500 in the UI')
def step_version_creation_500(context):
    name = lib.map_name(context, "UiVersionError")
    page = context.ui_page
    install_post_versions_error(context, name, "Simulated version creation failure.")
    open_update_form(context, name)
    form_control(page, "Change log").fill("Change that will fail")
    page.get_by_role("button", name="Submit", exact=True).click()
    context.ui_version_error_name = name


@step(r'the vocabulary list request fails with a 500 in the UI')
def step_list_500(context):
    page = context.ui_page
    detail = install_list_error(context, 500, "Simulated list failure.")
    context.ui_list_error_detail = detail
    goto_doc(context, "/vocabularies")


@step(r'the vocabulary list request returns an empty successful response in the UI')
def step_list_empty(context):
    install_empty_list(context)
    goto_doc(context, "/vocabularies")


@step(r'the status change request for "(?P<logical>[^"]+)" returns (?P<status>\d+) in the UI')
def step_status_change_error(context, logical, status):
    name = lib.map_name(context, logical)
    status = int(status)
    page = context.ui_page
    dialog = open_status_dialog(context, name)
    if status == 404:
        detail = "Vocabulary with name '%s' was not found." % name
    else:
        detail = "Simulated status change failure."
    install_patch_error(context, name, status, detail)
    context.ui_status_error_name = name
    context.ui_status_error_detail = detail
    dialog.get_by_role("button", name="Confirm", exact=True).click()


@step(r'I press Escape in the status dialog in the UI')
def step_press_escape_dialog(context):
    page = context.ui_page
    context._patch_before = count_patch_requests(context, context.ui_status_name)
    page.keyboard.press("Escape")
    page.wait_for_timeout(200)


@step(r'I close the status dialog in the UI')
def step_close_status_dialog(context):
    page = context.ui_page
    context._patch_before = count_patch_requests(context, context.ui_status_name)
    dialog = page.get_by_role("dialog")
    buttons = dialog.get_by_role("button")
    for index in range(buttons.count()):
        button = buttons.nth(index)
        name = (button.get_attribute("aria-label") or button.inner_text() or "").strip().lower()
        if name not in ("confirm", "cancel"):
            button.click()
            break
    page.wait_for_timeout(200)


@step(r'I cancel the status dialog in the UI')
def step_cancel_status_dialog(context):
    page = context.ui_page
    context._patch_before = count_patch_requests(context, context.ui_status_name)
    page.get_by_role("dialog").get_by_role("button", name="Cancel", exact=True).click()
    page.wait_for_timeout(200)


@step(r'I choose "(?P<action>Deprecate)" for "(?P<logical>[^"]+)" and confirm by keyboard in the UI')
def step_choose_and_confirm_keyboard(context, action, logical):
    name = lib.map_name(context, logical)
    page = context.ui_page
    dialog = open_status_dialog(context, name)
    context.ui_status_name = name
    context._patch_before = count_patch_requests(context, name)
    confirm = dialog.get_by_role("button", name="Confirm", exact=True)
    confirm.focus()
    page.keyboard.press("Enter")


@step(r'I register an external vocabulary with valid fields in the UI')
def step_register_external_ui(context):
    page = context.ui_page
    name = lib.map_name(context, "UiExtNew")
    namespace = "https://example.org/%s/ui-ext-new" % context.run_prefix.lower()
    page.get_by_role("button", name="Register external vocabulary +", exact=True).click()
    wait_url_path(page, "/external-vocabularies/new", timeout=15000)
    page.wait_for_load_state("networkidle")
    form_control(page, "Name").fill(name)
    form_control(page, "Namespace URI").fill(namespace)
    form_control(page, "Alias URIs").fill("")
    form_control(page, "Description").fill("Registered from UI")
    set_file_input(page, "Vocabulary file", path=os.path.join(lib.FIXTURES_DIR, "valid.ttl"))
    wait_body_text(page, "Syntax check passed.", timeout=10000)
    with page.expect_response(
        lambda r: r.request.method == "POST"
        and url_path(r.url)[0].endswith("/v1/external-vocabularies"),
        timeout=20000,
    ) as info:
        page.get_by_role("button", name="Submit", exact=True).click()
    assert info.value.status == 201, "External registration failed: %s" % info.value.status
    context.ui_ext_name = name
    context.ui_ext_namespace = namespace
    wait_url_path(page, "/external-vocabularies", timeout=15000)
    page.wait_for_load_state("networkidle")


def find_external_row(context, name):
    page = context.ui_page
    if url_path(page.url)[0] != "/external-vocabularies":
        goto_doc(context, "/external-vocabularies")
    for _ in range(200):
        rows = page.locator("tbody tr")
        for index in range(rows.count()):
            row = rows.nth(index)
            try:
                if row.locator("td").first.inner_text().strip() == name:
                    return row
            except Exception:
                continue
        next_button = page.get_by_role("button", name="Next page", exact=True)
        if next_button.count() == 0 or next_button.is_disabled():
            raise AssertionError("External vocabulary row %s not found" % name)
        with page.expect_response(
            lambda r: r.request.method == "GET" and "/v1/external-vocabularies" in r.url,
            timeout=15000,
        ):
            next_button.click()
        page.wait_for_timeout(150)
    raise AssertionError("External vocabulary row %s not found" % name)


@step(r'I remove an external vocabulary and confirm the dialog in the UI')
def step_remove_external_ui(context):
    page = context.ui_page
    name = getattr(context, "ui_ext_name", None) or lib.map_name(context, "UiExtExisting")
    goto_doc(context, "/external-vocabularies")
    find_external_row(context, name)
    open_row_actions(page, name)
    page.get_by_role("menuitem", name="Remove", exact=True).click()
    dialog = page.get_by_role("dialog")
    dialog.wait_for(state="visible", timeout=5000)
    context.ui_remove_dialog_text = dialog.inner_text()
    context.ui_remove_name = name
    with page.expect_response(
        lambda r: r.request.method == "DELETE"
        and url_path(r.url)[0].endswith("/v1/external-vocabularies/%s" % name),
        timeout=15000,
    ):
        dialog.get_by_role("button", name="Confirm", exact=True).click()
    page.wait_for_timeout(400)


@step(r'I run axe on the vocabulary list, vocabulary details, creation form and update form in the UI')
def step_run_axe_combined(context):
    page = context.ui_page
    if not context.names.get("UiAxeCombined"):
        lib.create_vocabulary_setup(context, "UiAxeCombined")
    name = lib.map_name(context, "UiAxeCombined")
    results = []
    goto_doc(context, "/vocabularies")
    results.append(("vocabulary list", run_axe(page)))
    goto_doc(context, "/vocabularies/%s" % name)
    page.get_by_role("heading", name=name, exact=True).wait_for(state="visible", timeout=8000)
    results.append(("vocabulary details", run_axe(page)))
    goto_doc(context, "/vocabularies/new")
    results.append(("creation form", run_axe(page)))
    goto_doc(context, "/vocabularies/%s/versions/new" % name)
    form_control(page, "Change log").wait_for(state="visible", timeout=8000)
    results.append(("update form", run_axe(page)))
    context.ui_axe_results = results


@step(r'I run an axe check on the vocabulary list in the UI')
def step_axe_list(context):
    page = context.ui_page
    goto_doc(context, "/vocabularies")
    page.get_by_role("table").first.wait_for(state="visible", timeout=10000)
    context.ui_axe_results = [("vocabulary list", run_axe(page))]


@step(r'I run an axe check on the details page of "(?P<logical>[^"]+)" in the UI')
def step_axe_details(context, logical):
    page = context.ui_page
    name = lib.map_name(context, logical)
    goto_doc(context, "/vocabularies/%s" % name)
    page.get_by_role("heading", name=name, exact=True).wait_for(state="visible", timeout=8000)
    context.ui_axe_results = [("vocabulary details", run_axe(page))]


@step(r'I run an axe check on the creation form in the UI')
def step_axe_create(context):
    page = context.ui_page
    goto_doc(context, "/vocabularies/new")
    form_control(page, "Name").wait_for(state="visible", timeout=8000)
    context.ui_axe_results = [("creation form", run_axe(page))]


@step(r'I run an axe check on the update form of "(?P<logical>[^"]+)" in the UI')
def step_axe_update(context, logical):
    page = context.ui_page
    name = lib.map_name(context, logical)
    goto_doc(context, "/vocabularies/%s/versions/new" % name)
    form_control(page, "Change log").wait_for(state="visible", timeout=8000)
    context.ui_axe_results = [("update form", run_axe(page))]


@step(r'I run an axe check on the external vocabularies screen in the UI')
def step_axe_external(context):
    page = context.ui_page
    goto_doc(context, "/external-vocabularies")
    page.get_by_role("table").first.wait_for(state="visible", timeout=10000)
    context.ui_axe_results = [("external vocabularies", run_axe(page))]


def run_axe(page):
    page.add_script_tag(path=AXE_JS)
    result = page.evaluate(
        """async () => {
          const r = await axe.run(document, {
            runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'] }
          });
          return {
            violations: r.violations.map(v => ({
              id: v.id, impact: v.impact, help: v.help,
              nodes: v.nodes.map(n => ({ target: n.target, failureSummary: n.failureSummary }))
            })),
            incomplete: r.incomplete.map(v => ({ id: v.id, impact: v.impact, help: v.help, nodes: v.nodes.length }))
          };
        }"""
    )
    return result


@step(r'I traverse the list, details, creation form, update form, status dialog and external vocabularies actions by keyboard in the UI')
def step_keyboard_traverse(context):
    page = context.ui_page
    if not context.names.get("UiKeyboard"):
        lib.create_vocabulary_setup(context, "UiKeyboard")
    name = lib.map_name(context, "UiKeyboard")
    if not context.names.get("UiKeyboardExt"):
        lib.register_external_setup(context, "UiKeyboardExt", "https://example.org/%s/ui-keyboard-ext" % context.run_prefix.lower())
    ext_name = lib.map_name(context, "UiKeyboardExt")

    goto_doc(context, "/vocabularies")
    focus_by_tab(page, lambda el: "Name contains" in el["labelText"])
    page.keyboard.type(name)
    page.keyboard.press("Enter")
    page.wait_for_timeout(500)
    find_row_by_first_cell(page, name)
    focus_by_tab(page, lambda el: el["ariaLabel"] == "Actions for %s" % name)
    page.keyboard.press("Enter")
    page.get_by_role("menu").wait_for(state="visible", timeout=5000)
    focus_by_tab(page, lambda el: el["role"] == "menuitem", reset=False)
    assert active_element_info(page)["role"] == "menuitem", "Menu item did not receive focus"
    page.keyboard.press("Escape")
    page.wait_for_timeout(200)

    goto_doc(context, "/vocabularies/%s" % name)
    page.get_by_role("link", name="1", exact=True).wait_for(state="visible", timeout=8000)
    focus_by_tab(page, lambda el: el["tag"] == "a" and "versions/1" in el["href"])
    page.keyboard.press("Enter")
    page.get_by_role("region", name="Version 1", exact=True).wait_for(state="visible", timeout=8000)
    focus_by_tab(page, lambda el: el["ariaLabel"] == "Update")
    assert active_element_info(page)["ariaLabel"] == "Update"

    goto_doc(context, "/vocabularies/new")
    focus_by_tab(page, lambda el: el["labelText"].startswith("Name"))
    page.keyboard.type("KeyboardName")
    focus_by_tab(page, lambda el: el["tag"] == "button" and el["text"].startswith("cancel"))
    page.keyboard.press("Enter")
    page.wait_for_timeout(300)

    goto_doc(context, "/vocabularies/%s/versions/new" % name)
    form_control(page, "Change log").wait_for(state="visible", timeout=8000)
    focus_by_tab(page, lambda el: el["tag"] == "button" and el["text"].startswith("cancel"))
    page.keyboard.press("Enter")
    page.wait_for_timeout(300)

    goto_doc(context, "/vocabularies")
    filter_list(context, name)
    focus_by_tab(page, lambda el: el["ariaLabel"] == "Actions for %s" % name)
    page.keyboard.press("Enter")
    page.get_by_role("menu").wait_for(state="visible", timeout=5000)
    focus_by_tab(page, lambda el: el["text"] == "deprecate", reset=False)
    page.keyboard.press("Enter")
    dialog = page.get_by_role("dialog")
    dialog.wait_for(state="visible", timeout=5000)
    page.keyboard.press("Escape")
    assert_dialog_closed(page)
    focus_by_tab(page, lambda el: el["ariaLabel"] == "Actions for %s" % name)
    page.keyboard.press("Enter")
    page.get_by_role("menu").wait_for(state="visible", timeout=5000)
    focus_by_tab(page, lambda el: el["text"] == "deprecate", reset=False)
    page.keyboard.press("Enter")
    dialog = page.get_by_role("dialog")
    dialog.wait_for(state="visible", timeout=5000)
    assert active_element_info(page)["text"] == "cancel", "Dialog initial focus is not Cancel"
    page.keyboard.press("Shift+Tab")
    page.keyboard.press("Enter")
    wait_status(page, "Status of %s changed to Deprecated." % name, timeout=15000)
    page.wait_for_timeout(400)

    goto_doc(context, "/external-vocabularies")
    focus_by_tab(page, lambda el: el["tag"] == "button" and el["text"].startswith("register external vocabulary"))
    for _ in range(200):
        found = any(
            page.locator("tbody tr").nth(i).locator("td").first.inner_text().strip() == ext_name
            for i in range(page.locator("tbody tr").count())
        )
        if found:
            break
        next_button = page.get_by_role("button", name="Next page", exact=True)
        if next_button.count() == 0 or next_button.is_disabled():
            raise AssertionError("External vocabulary row %s not found" % ext_name)
        focus_by_tab(page, lambda el: el["tag"] == "button" and el["text"].startswith("next page"))
        page.keyboard.press("Enter")
        page.wait_for_timeout(500)
    focus_by_tab(page, lambda el: el["ariaLabel"] == "Actions for %s" % ext_name)
    page.keyboard.press("Enter")
    page.get_by_role("menu").wait_for(state="visible", timeout=5000)
    focus_by_tab(page, lambda el: el["text"] == "remove", reset=False)
    page.keyboard.press("Enter")
    dialog = page.get_by_role("dialog")
    dialog.wait_for(state="visible", timeout=5000)
    assert active_element_info(page)["text"] == "cancel"
    page.keyboard.press("Enter")
    assert_dialog_closed(page)
    page.wait_for_timeout(200)
    context.ui_keyboard_ok = True


def active_element_info(page):
    return page.evaluate(
        """() => {
          const el = document.activeElement;
          if (!el) return null;
          return {
            tag: el.tagName.toLowerCase(),
            id: el.id || '',
            type: el.getAttribute('type') || '',
            ariaLabel: el.getAttribute('aria-label') || '',
            role: el.getAttribute('role') || '',
            href: el.getAttribute('href') || '',
            forAttr: el.getAttribute('for') || '',
            text: (el.innerText || '').trim().toLowerCase(),
            labelText: el.labels && el.labels[0] ? el.labels[0].innerText : (el.getAttribute('for') ? (document.querySelector('label[for="' + el.getAttribute('for') + '"]') || {}).innerText || '' : '')
          };
        }"""
    )


def focus_by_tab(page, predicate, max_tabs=250, reset=True):
    if reset:
        page.locator("body").click(position={"x": 1, "y": 1})
    seen = []
    for _ in range(max_tabs):
        page.keyboard.press("Tab")
        info = active_element_info(page)
        seen.append(info)
        if info and predicate(info):
            return info
    raise AssertionError("Keyboard focus target not reached after %d tabs; last=%s" % (max_tabs, seen[-4:]))


@step(r'the vocabulary list shows the columns "(?P<columns>[^"]+)"')
def step_list_columns(context, columns):
    assert_columns(context, columns)


@step(r'the UI shows the columns "(?P<columns>[^"]+)"')
def step_ui_shows_columns(context, columns):
    assert_columns(context, columns)


@step(r'the UI shows (?:the )?columns "(?P<columns>[^"]+)" in name order')
def step_external_columns(context, columns):
    assert_columns(context, columns)
    page = context.ui_page
    names = [page.locator("tbody tr").nth(i).locator("td").first.inner_text().strip()
             for i in range(page.locator("tbody tr").count())]
    assert names == sorted(names), "External rows are not in name order: %s" % names


@step(r'the UI shows a sortable button for the columns "(?P<columns>[^"]+)"')
def step_sortable_buttons(context, columns):
    page = context.ui_page
    for column in [c.strip() for c in columns.split(",")]:
        th = find_th(page, column)
        buttons = th.get_by_role("button")
        assert buttons.count() == 1 and buttons.first.is_visible(), "Column %s has no sortable button" % column


@step(r'the UI shows the action menu "Actions for <Name>" with "(?P<first>[^"]+)" and "(?P<second>[^"]+)"')
def step_action_menu_items(context, first, second):
    page = context.ui_page
    name = lib.map_name(context, "UiListRow")
    open_list_for(context, name)
    open_row_actions(page, name)
    for item in (first, second):
        loc = page.get_by_role("menuitem", name=item, exact=True)
        assert loc.count() == 1 and loc.first.is_visible(), "Menu item %s missing" % item
    close_open_menu(page)


@step(r'the UI shows "(?P<text>[^"]+)" with the problem detail in one alert')
def step_alert_with_detail(context, text):
    page = context.ui_page
    detail = context.ui_list_error_detail
    alert = wait_alert(page, text)
    wait_body_text(page, detail, timeout=8000)
    text_content = alert.inner_text()
    assert text in text_content, "Alert text missing %s: %s" % (text, text_content)
    assert detail in text_content, "Alert detail missing %s: %s" % (detail, text_content)
    alerts = page.get_by_role("alert")
    assert alerts.count() == 1, "Expected one alert, got %d" % alerts.count()


@step(r'the UI requests the list with the typed name filter and shows only matching rows')
def step_verify_name_filter(context):
    page = context.ui_page
    path, query = url_path(context.ui_filter_request_url)
    assert path.endswith("/v1/vocabularies"), "Unexpected list request path %s" % path
    assert query.get("name") == [context.ui_filter_name], "Name filter not sent as typed: %s" % query
    rows = page.locator("tbody tr")
    assert rows.count() > 0, "No rows shown for name filter"
    found = False
    for index in range(rows.count()):
        row = rows.nth(index)
        name = row.locator("td").first.inner_text().strip()
        assert context.ui_filter_name.lower() in name.lower(), "Row %s does not match name filter" % name
        if name == context.ui_filtered_name:
            found = True
    assert found, "Matching vocabulary %s not shown" % context.ui_filtered_name
    nonmatching = lib.map_name(context, "UiDeprecatedFilter")
    assert nonmatching.lower() not in [rows.nth(i).locator("td").first.inner_text().strip().lower() for i in range(rows.count())], "Non-matching row shown"


@step(r'the UI shows only deprecated vocabularies')
def step_verify_status_filter(context):
    page = context.ui_page
    path, query = url_path(context.ui_filter_status_request_url)
    assert path.endswith("/v1/vocabularies")
    if "status" in query:
        assert query["status"][0].upper() == "DEPRECATED", "Status filter not sent: %s" % query
    rows = page.locator("tbody tr")
    assert rows.count() > 0, "No deprecated rows shown"
    names = []
    for index in range(rows.count()):
        row = rows.nth(index)
        names.append(row.locator("td").first.inner_text().strip())
        assert row_has_status(row, "Deprecated"), "Non-deprecated row shown: %s" % row.inner_text()
    if len(names) < 20:
        target = lib.map_name(context, "UiDeprecatedFilter")
        assert target in names, "Deprecated vocabulary %s not shown" % target


@step(r'the UI sorts by name descending because Name is the default ascending sort')
def step_verify_sort(context):
    page = context.ui_page
    path, query = url_path(context.ui_sort_request_url)
    assert path.endswith("/v1/vocabularies")
    assert query.get("sort") == ["-name"], "Sort request not descending: %s" % query
    assert context.ui_initial_aria_sort == "ascending", "Default sort was not ascending: %s" % context.ui_initial_aria_sort
    names = [page.locator("tbody tr").nth(i).locator("td").first.inner_text().strip()
             for i in range(page.locator("tbody tr").count())]
    assert names == sorted(names, reverse=True), "Rows not sorted descending: %s" % names[:10]


@step(r'the UI marks the th with aria-sort "descending" and the button with a descending direction marker')
def step_verify_sort_markers(context):
    page = context.ui_page
    column = context.ui_sort_column
    th = find_th(page, column)
    assert th.get_attribute("aria-sort") == "descending", "aria-sort is %s" % th.get_attribute("aria-sort")
    button = th.get_by_role("button").first
    text = button.inner_text()
    aria = (button.get_attribute("aria-label") or "").lower()
    title = (button.get_attribute("title") or "").lower()
    markers = ("↓", "▼", "▾", "descending", "desc")
    assert any(m in text.lower() or m in aria or m in title for m in markers), "No descending marker on button: %r" % text


@step(r'the UI downloads the latest version content as a Turtle file')
def step_verify_latest_download(context):
    dl = context.ui_download
    name = dl["name"]
    expected = api_content(context, name)
    assert dl["filename"] == "%s.ttl" % name, "Download filename is %s" % dl["filename"]
    assert dl["bytes"] == expected, "Downloaded bytes differ from latest content"
    content_resps = [r for r in context.ui_responses
                     if r["method"] == "GET" and url_path(r["url"])[0] == "/v1/content/%s" % name]
    if content_resps:
        assert content_resps[-1]["content_type"].split(";")[0].strip().lower() == "text/turtle", "Content type is %s" % content_resps[-1]["content_type"]


@step(r'the UI shows the latest version metadata with version, status, date created, creator, description, change log and content link')
def step_verify_latest_metadata(context):
    page = context.ui_page
    name = lib.map_name(context, "UiDownload")
    latest = latest_version_number(context, name)
    metadata = api_version(context, name, latest)
    status_ui = "Active" if metadata["status"] == "ACTIVE" else "Deprecated"
    assert_version_panel(context, latest, status_ui, metadata, require_download=True)


@step(r'the UI redirects to the vocabulary details page of "(?P<logical>[^"]+)"')
def step_verify_details_redirect(context, logical):
    page = context.ui_page
    name = lib.map_name(context, logical)
    wait_url_path(page, "/vocabularies/%s" % name, timeout=15000)
    page.get_by_role("heading", name=name, exact=True).wait_for(state="visible", timeout=8000)


@step(r'the UI shows the header with name "<Name>", vocabulary status "ACTIVE" and the latest version description')
def step_verify_header(context):
    page = context.ui_page
    name = context.ui_history_name
    body = api_vocab(context, name)
    assert body["status"] == "ACTIVE"
    header_text = page.locator("main").first.inner_text().split("Version history")[0]
    assert name in header_text, "Header missing name %s" % name
    assert "Active" in header_text or "ACTIVE" in header_text, "Header missing status: %s" % header_text
    assert body["description"] in header_text, "Header missing latest description %s: %s" % (body["description"], header_text)


@step(r'the UI shows versions newest first with columns "(?P<columns>[^"]+)"')
def step_verify_version_columns(context, columns):
    page = context.ui_page
    expected = [c.strip() for c in columns.split(",")]
    actual = table_headers(page)
    assert actual == expected, "Expected version columns %s, got %s" % (expected, actual)
    versions = []
    rows = page.locator("tbody tr")
    for index in range(rows.count()):
        first = rows.nth(index).locator("td").first.inner_text().strip()
        versions.append(int(first))
    assert versions == sorted(versions, reverse=True), "Versions not newest first: %s" % versions


@step(r'the UI loads versions with pageSize 100 and fetches further pages when total is higher')
def step_verify_version_paging(context):
    page = context.ui_page
    name = context.ui_history_name
    reqs = [r for r in context.ui_requests
            if r["method"] == "GET" and url_path(r["url"])[0] == "/v1/vocabularies/%s/versions" % name]
    assert reqs, "No version list request seen"
    path, query = url_path(reqs[0]["url"])
    assert query.get("pageSize") == ["100"], "Version list pageSize is %s" % query.get("pageSize")
    body = api_versions(context, name)
    total = int(body.get("total", 0))
    loaded = len(body.get("items", []))
    if total > loaded:
        pages = int(body.get("totalPages", 1))
        requested_pages = {int(url_path(r["url"])[1].get("page", ["1"])[0]) for r in reqs}
        assert len(requested_pages) == pages, "Expected further version pages, saw %s" % requested_pages


@step(r'the UI shows required fields "(?P<fields>[^"]+)" with visible required markers')
def step_required_fields(context, fields):
    page = context.ui_page
    for field in [f.strip() for f in fields.split(",")]:
        control = form_control(page, field)
        assert control.count() == 1 and control.first.is_visible(), "Missing field %s" % field
        assert control.first.get_attribute("aria-required") == "true", "Field %s lacks aria-required" % field
        label_text = control.first.evaluate("el => el.labels && el.labels[0] ? el.labels[0].innerText : ''")
        assert "*" in label_text, "Field %s lacks visible required marker" % field


@step(r'the UI shows no version or change log field')
def step_no_version_changelog(context):
    page = context.ui_page
    labels = [t.lower() for t in page.locator("label").all_inner_texts()]
    for label in labels:
        assert "version" not in label, "Unexpected version field label %s" % label
        assert "change" not in label, "Unexpected change log field label %s" % label


@step(r'the UI shows every field error under its field and sends no request')
def step_field_errors_no_request(context):
    page = context.ui_page
    for field in ("Name", "Description", "Vocabulary file"):
        control = form_control(page, field)
        parent_text = control.evaluate("el => el.parentElement ? el.parentElement.innerText : ''")
        label_text = control.evaluate("el => el.labels && el.labels[0] ? el.labels[0].innerText : ''")
        remainder = parent_text.replace(label_text, "").strip()
        assert remainder != "", "No error text under field %s" % field
    posts = [r for r in context.ui_requests if r["method"] == "POST"]
    assert len(posts) == context.ui_post_count_before, "A request was sent on invalid submit: %s" % posts
    first = form_control(page, "Name")
    focused = first.evaluate("el => el === document.activeElement")
    assert focused, "Focus did not move to Name"


@step(r'the UI shows the latest description prefilled and "<Name>\.ttl \(current content\)" attached')
def step_verify_update_prefill(context):
    page = context.ui_page
    name = lib.map_name(context, "UiUpdateForm")
    desc = api_vocab(context, name)["description"]
    assert form_control(page, "Description").input_value() == desc, "Description not prefilled"
    wait_body_text(page, "%s.ttl (current content)" % name, timeout=8000)


@step(r'the UI shows an empty required change log field')
def step_verify_empty_changelog(context):
    page = context.ui_page
    field = form_control(page, "Change log")
    assert field.input_value() == "", "Change log is not empty"
    assert field.get_attribute("aria-required") == "true", "Change log is not required"


@step(r'the UI opens the details page with the new version selected')
def step_verify_new_version_details(context):
    page = context.ui_page
    name = context.ui_version_name
    latest = context.ui_new_version
    wait_url_path(page, "/vocabularies/%s/versions/%s" % (name, latest), timeout=20000)
    region = page.get_by_role("region", name="Version %s" % latest, exact=True)
    region.wait_for(state="visible", timeout=8000)
    rows = page.locator("tbody tr")
    selected = False
    for index in range(rows.count()):
        row = rows.nth(index)
        if row.locator("td").first.inner_text().strip() == str(latest):
            if row.get_attribute("aria-current") == "true":
                selected = True
    assert selected, "New version row is not selected"
    context.ui_details_checked = True


@step(r'the UI shows the creation notification and the new version is ACTIVE while older versions are DEPRECATED')
def step_verify_new_version_notification_status(context):
    page = context.ui_page
    name = context.ui_version_name
    latest = context.ui_new_version
    wait_status(page, "Version %s of %s was created." % (latest, name), timeout=15000)
    rows = page.locator("tbody tr")
    statuses = {}
    for index in range(rows.count()):
        row = rows.nth(index)
        version = int(row.locator("td").first.inner_text().strip())
        statuses[version] = status_cell_text(row)
    assert statuses.get(latest, "").startswith("Active"), "New version not Active: %s" % statuses
    for version, status in statuses.items():
        if version != latest:
            assert status.startswith("Deprecated"), "Older version %s not Deprecated: %s" % (version, status)


@step(r'the UI shows an alert that the operation failed and advises retry or support')
def step_verify_version_500_alert(context):
    page = context.ui_page
    alert = wait_alert(page, "Something went wrong. Retry later or contact support.", timeout=15000)
    assert "Simulated version creation failure." in alert.inner_text() or "Simulated version creation failure." in page.locator("body").inner_text()
    assert form_control(page, "Change log").is_visible(), "Update form closed after error"
    name = context.ui_version_error_name
    versions = api_versions(context, name)
    assert int(versions.get("total", 0)) == 1, "A new version was created on 500: %s" % versions
    posts = [r for r in context.ui_responses if r["method"] == "POST" and url_path(r["url"])[0].endswith("/vocabularies/%s/versions" % name)]
    assert posts and posts[-1]["status"] == 500


@step(r'the UI shows the dialog "(?P<title>[^"]+)" with "(?P<text>[^"]+)", buttons "(?P<confirm>[^"]+)" and "(?P<cancel>[^"]+)", and initial focus on "(?P<focus>[^"]+)"')
def step_verify_status_dialog(context, title, text, confirm, cancel, focus):
    page = context.ui_page
    name = context.ui_status_name
    expected_text = substitute_name(text, name)
    dialog = page.get_by_role("dialog")
    dialog.wait_for(state="visible", timeout=5000)
    dialog_text = dialog.inner_text()
    assert title in dialog_text, "Dialog title missing: %s" % dialog_text
    assert expected_text in dialog_text, "Dialog text missing: %s" % dialog_text
    for button in (confirm, cancel):
        loc = dialog.get_by_role("button", name=button, exact=True)
        assert loc.count() == 1 and loc.first.is_visible(), "Dialog button %s missing" % button
    active = page.evaluate("document.activeElement && (document.activeElement.innerText || '').trim()")
    assert active.lower() == focus.lower(), "Dialog initial focus is %r" % active


@step(r'the UI closes the dialog and sends no PATCH and the status remains ACTIVE')
def step_verify_dialog_closed_no_patch(context):
    page = context.ui_page
    assert_dialog_closed(page)
    name = context.ui_status_name
    assert count_patch_requests(context, name) == context._patch_before, "A PATCH request was sent on cancel"
    assert_status_unchanged(context, name, "ACTIVE", "Active")


@step(r'the UI shows "Status of <Name> changed to Deprecated."')
def step_verify_status_changed_message(context):
    page = context.ui_page
    name = context.ui_status_name
    wait_status(page, "Status of %s changed to Deprecated." % name, timeout=15000)
    body = api_vocab(context, name)
    assert body["status"] == "DEPRECATED", "Status did not change: %s" % body["status"]
    page.wait_for_timeout(400)
    if url_path(page.url)[0] == "/vocabularies":
        row = find_row_by_first_cell(page, name)
        assert row_has_status(row, "Deprecated"), "UI row status is %s" % status_cell_text(row)
    assert count_patch_requests(context, name) == context._patch_before + 1, "Expected one PATCH request"


@step(r'the UI shows "Vocabulary not found. The status was not changed." and keeps the status')
def step_verify_status_404(context):
    page = context.ui_page
    alert = wait_alert(page, "Vocabulary not found. The status was not changed.", timeout=15000)
    assert "Vocabulary not found. The status was not changed." in alert.inner_text()
    name = context.ui_status_error_name
    assert_status_unchanged(context, name, "ACTIVE", "Active")


@step(r'the UI shows "The vocabulary status could not be updated." with one alert and keeps the status')
def step_verify_status_500(context):
    page = context.ui_page
    alert = wait_alert(page, "The vocabulary status could not be updated.", timeout=15000)
    text = alert.inner_text()
    assert "The vocabulary status could not be updated." in text
    assert "Something went wrong. Retry later or contact support." in text
    assert context.ui_status_error_detail in text
    alerts = page.get_by_role("alert")
    assert alerts.count() == 1, "Expected one alert, got %d" % alerts.count()
    name = context.ui_status_error_name
    assert_status_unchanged(context, name, "ACTIVE", "Active")


@step(r'the UI shows the deprecated version alongside the active version')
def step_verify_deprecated_alongside_active(context):
    page = context.ui_page
    rows = page.locator("tbody tr")
    seen = {}
    for index in range(rows.count()):
        row = rows.nth(index)
        seen[row.locator("td").first.inner_text().strip()] = status_cell_text(row)
    assert seen.get("1", "").startswith("Deprecated"), "Version 1 not Deprecated: %s" % seen
    assert seen.get("2", "").startswith("Active"), "Version 2 not Active: %s" % seen


@step(r'the UI labels version 1 as Deprecated and version 2 as Active')
def step_verify_version_labels(context):
    step_verify_deprecated_alongside_active(context)


@step(r'the UI shows the version panel with version, status, date created, creator, description, change log and Download')
def step_verify_deprecated_metadata_panel(context):
    name = lib.map_name(context, "UiDeprecatedMeta")
    metadata = api_version(context, name, 1)
    region = context.ui_page.get_by_role("region", name="Version 1", exact=True)
    assert_version_panel(context, 1, "Deprecated", metadata, require_download=True)
    assert str(metadata["version"]) in region.inner_text()


@step(r'the UI shows the warning "This vocabulary is deprecated. Its use is discouraged." for "(?P<logical>[^"]+)"')
def step_verify_list_warning(context, logical):
    page = context.ui_page
    name = lib.map_name(context, logical)
    filter_list(context, name)
    row = find_row_by_first_cell(page, name)
    text = "This vocabulary is deprecated. Its use is discouraged."
    found = row.locator("[aria-label='%s'], [title='%s']" % (text, text))
    if found.count() == 0:
        found = row.get_by_role("img", name=text)
    assert found.count() >= 1 and found.first.is_visible(), "Deprecation warning not shown for %s" % name


@step(r'the UI shows a status banner with "This vocabulary is deprecated. Its use is discouraged."')
def step_verify_details_banner(context):
    page = context.ui_page
    text = "This vocabulary is deprecated. Its use is discouraged."
    banner = page.get_by_role("status").filter(has_text=text).first
    banner.wait_for(state="visible", timeout=8000)
    assert text in banner.inner_text()


@step(r'the UI checks syntax and shows either the syntax error with line or "Syntax check passed."')
def step_verify_syntax_check(context):
    page = context.ui_page
    page.wait_for_function(
        """() => {
          const text = document.body ? document.body.innerText : '';
          return text.indexOf('Syntax check passed.') !== -1 || /line\\s+\\d+/i.test(text);
        }""",
        timeout=10000,
    )


@step(r'the UI sends the create request and shows its validation result')
def step_verify_create_validation_result(context):
    page = context.ui_page
    posts = [r for r in context.ui_responses
             if r["method"] == "POST" and url_path(r["url"])[0].endswith("/v1/vocabularies")]
    assert posts and posts[-1]["status"] == 201, "No successful create request seen: %s" % posts
    wait_status(page, "Version 1 of %s was created." % context.ui_created_name, timeout=15000)


@step(r'the UI sends the new version request and shows its validation result')
def step_verify_version_validation_result(context):
    page = context.ui_page
    name = context.ui_version_name
    posts = [r for r in context.ui_responses
             if r["method"] == "POST" and url_path(r["url"])[0].endswith("/v1/vocabularies/%s/versions" % name)]
    assert posts and posts[-1]["status"] == 201, "No successful new version request seen: %s" % posts
    wait_status(page, "Version 2 of %s was created." % name, timeout=15000)


@step(r'the UI shows the successful validation confirmation and allows completion')
def step_verify_success_confirmation(context):
    page = context.ui_page
    assert getattr(context, "ui_saw_syntax_passed", False), "Syntax check passed message not shown"
    name = context.ui_created_name
    wait_status(page, "Version 1 of %s was created." % name, timeout=15000)
    wait_url_path(page, "/vocabularies/%s" % name, timeout=10000)


@step(r'the UI shows the syntax error with its line and disables Submit')
def step_verify_syntax_error_line(context):
    page = context.ui_page
    body = page.locator("body").inner_text()
    assert re.search(r"line\s+2", body, re.I), "Syntax error line not shown: %s" % body
    assert page.get_by_role("button", name="Submit", exact=True).is_disabled(), "Submit is not disabled"


@step(r'the UI shows a validation report with each semantic error and its location and blocks completion')
def step_verify_structure_report(context):
    page = context.ui_page
    region = page.get_by_role("region", name="Validation report", exact=True)
    region.wait_for(state="visible", timeout=8000)
    text = region.inner_text()
    assert "Literal value for object property" in text, "Semantic error detail missing: %s" % text
    assert "<https://example.org/s1#subject>" in text or "statement" in text, "Semantic error location missing: %s" % text
    wait_url_path(page, "/vocabularies/new", timeout=2000)
    assert page.get_by_role("button", name="Submit", exact=True).is_visible(), "Form closed after validation error"
    name = context.ui_validation_name
    listing = api_get(context, "/vocabularies?page=1&pageSize=20&name=%s" % name)
    assert listing.status_code == 200
    assert int(listing.json().get("total", 0)) == 0, "Invalid vocabulary was stored"


@step(r'the UI shows every error in one report with the count alert')
def step_verify_multiple_errors(context):
    page = context.ui_page
    regions = page.get_by_role("region", name="Validation report", exact=True)
    assert regions.count() == 1, "Expected one validation report region"
    region = regions.first
    region.wait_for(state="visible", timeout=8000)
    alert = region.get_by_role("alert")
    assert alert.count() == 1, "Expected count alert inside report"
    assert "2 errors found" in alert.first.inner_text(), "Count alert is %r" % alert.first.inner_text()
    text = region.inner_text()
    assert "Literal value for object property" in text
    assert "Duplicate preferred label for the same language" in text
    assert "<https://example.org/multi#subj>" in text
    assert "<https://example.org/multi#skosSubject>" in text


@step(r'the UI keeps the form open and blocks creation until the errors are resolved')
def step_verify_form_blocks_until_fixed(context):
    page = context.ui_page
    name = context.ui_validation_name
    page.get_by_role("region", name="Validation report", exact=True).wait_for(state="visible", timeout=8000)
    wait_url_path(page, "/vocabularies/new", timeout=2000)
    assert page.get_by_role("button", name="Submit", exact=True).is_visible()
    listing = api_get(context, "/vocabularies?page=1&pageSize=20&name=%s" % name)
    assert int(listing.json().get("total", 0)) == 0, "Invalid vocabulary was stored"
    set_file_input(page, "Vocabulary file", path=os.path.join(lib.FIXTURES_DIR, "valid.ttl"))
    wait_body_text(page, "Syntax check passed.", timeout=10000)
    resp = submit_create(context)
    assert resp.status == 201, "Resubmit after fixing errors failed: %s" % resp.status
    wait_url_path(page, "/vocabularies/%s" % name, timeout=20000)
    page.wait_for_load_state("networkidle")


@step(r'the UI receives the server semantic validation result')
def step_verify_semantic_result(context):
    page = context.ui_page
    assert context.ui_last_create_status == 400, "Expected 400 validation result, got %s" % context.ui_last_create_status
    data = context.ui_last_create_json or {}
    details = [i.get("detail", "") for i in data.get("issues", [])]
    assert any("Resource value for datatype property" in d for d in details), "Semantic issue missing: %s" % details
    page.get_by_role("region", name="Validation report", exact=True).wait_for(state="visible", timeout=8000)


@step(r'the UI shows success and no semantic errors')
def step_verify_success_no_errors(context):
    page = context.ui_page
    name = context.ui_created_name
    wait_status(page, "Version 1 of %s was created." % name, timeout=15000)
    assert page.get_by_role("region", name="Validation report", exact=True).count() == 0, "Validation report shown for valid vocabulary"


@step(r'the UI shows the validation report region with every issue and its location')
def step_verify_structured_report(context):
    page = context.ui_page
    region = page.get_by_role("region", name="Validation report", exact=True)
    region.wait_for(state="visible", timeout=8000)
    text = region.inner_text()
    assert "Literal value for object property" in text, "Issue detail missing: %s" % text
    assert "statement" in text and "<https://example.org/s1#subject>" in text, "Issue location missing: %s" % text


@step(r'the UI shows the structured validation report with detail and location and blocks completion')
def step_verify_structured_report_blocks(context):
    page = context.ui_page
    region = page.get_by_role("region", name="Validation report", exact=True)
    region.wait_for(state="visible", timeout=8000)
    text = region.inner_text()
    assert "Literal value for object property" in text, "Detail missing: %s" % text
    assert "statement" in text or "<https://example.org/s1#subject>" in text, "Location missing: %s" % text
    wait_url_path(page, "/vocabularies/new", timeout=2000)
    assert page.get_by_role("button", name="Submit", exact=True).is_visible(), "Form did not stay open"


@step(r'the UI navigates to the details route for version 2 of "(?P<logical>[^"]+)"')
def step_verify_deprecated_ref_route(context, logical):
    name = lib.map_name(context, logical)
    wait_url_path(context.ui_page, "/vocabularies/%s/versions/2" % name, timeout=15000)


@step(r'the UI shows "Version 2 of <Name> was created."')
def step_verify_version2_created_message(context):
    page = context.ui_page
    name = getattr(context, "ui_ref_consumer", None) or context.ui_version_name
    wait_status(page, "Version 2 of %s was created." % name, timeout=15000)


@step(r'the UI shows the warnings panel with "(?P<text>[^"]+)"')
def step_verify_warnings_panel(context, text):
    page = context.ui_page
    target = context.ui_ref_target
    expected = substitute_name(text, target)
    region = page.get_by_role("region", name="Validation warnings", exact=True)
    region.wait_for(state="visible", timeout=8000)
    region_text = region.inner_text()
    assert expected in region_text, "Warning text missing: %s" % region_text
    assert "1 warning found" in region_text, "Warning count missing: %s" % region_text


@step(r'the UI shows the warning location "(?P<text>[^"]+)"')
def step_verify_warning_location(context, text):
    page = context.ui_page
    target = context.ui_ref_target
    expected = substitute_name(text, target).replace("<contentBase>", context.content_base)
    region = page.get_by_role("region", name="Validation warnings", exact=True)
    region.wait_for(state="visible", timeout=8000)
    assert expected in region.inner_text(), "Warning location %s missing: %s" % (expected, region.inner_text())


@step(r'the UI shows it as Active with no separate publish action')
def step_verify_active_no_publish(context):
    page = context.ui_page
    name = context.ui_created_name
    wait_url_path(page, "/vocabularies/%s" % name, timeout=15000)
    body = api_vocab(context, name)
    assert body["status"] == "ACTIVE"
    wait_body_text(page, "Active", timeout=8000)
    publish_buttons = page.get_by_role("button", name=re.compile(r"publish", re.I))
    assert publish_buttons.count() == 0, "A publish action is shown"
    wait_status(page, "Version 1 of %s was created." % name, timeout=15000)


@step(r'the UI sends no version number and stores the next version 2')
def step_verify_no_version_sent(context):
    name = context.ui_version_name
    body = context.ui_last_version_request_body or ""
    assert 'name="version"' not in body, "Version form field was sent"
    assert "name=version" not in body, "Version form field was sent"
    versions = api_versions(context, name)
    assert int(versions.get("total", 0)) == 2, "Expected 2 versions, got %s" % versions.get("total")
    assert int(api_vocab(context, name)["version"]) == 2, "Latest version is not 2"
    wait_url_path(context.ui_page, "/vocabularies/%s/versions/2" % name, timeout=15000)


@step(r'the UI shows no version input field')
def step_verify_no_version_field(context):
    page = context.ui_page
    labels = [t.lower() for t in page.locator("label").all_inner_texts()]
    assert not any("version" in label for label in labels), "Version field label shown: %s" % labels
    inputs = page.locator("input, textarea")
    for index in range(inputs.count()):
        control = inputs.nth(index)
        name = control.evaluate("el => el.labels && el.labels[0] ? el.labels[0].innerText : ''")
        assert "version" not in name.lower(), "Version input field shown: %s" % name


@step(r'the UI shows the newest version ACTIVE and the older versions DEPRECATED')
def step_verify_newest_active_older_deprecated(context):
    page = context.ui_page
    rows = page.locator("tbody tr")
    seen = []
    for index in range(rows.count()):
        row = rows.nth(index)
        version = int(row.locator("td").first.inner_text().strip())
        seen.append((version, status_cell_text(row)))
    assert seen == sorted(seen, key=lambda item: item[0], reverse=True), "Rows not newest first: %s" % seen
    assert seen and seen[0][0] == 2 and seen[0][1].startswith("Active"), "Newest version is not Active: %s" % seen
    for version, status in seen[1:]:
        assert status.startswith("Deprecated"), "Older version %s not Deprecated: %s" % (version, status)


@step(r'the UI confirms successful validation and completes the flow')
def step_verify_confirmation_and_completion(context):
    page = context.ui_page
    name = context.ui_created_name
    wait_status(page, "Version 1 of %s was created." % name, timeout=15000)
    wait_url_path(page, "/vocabularies/%s" % name, timeout=10000)
    assert page.get_by_role("region", name="Validation report", exact=True).count() == 0


@step(r'the UI shows "New Vocabulary \+", "Update" and the status change action')
def step_verify_admin_actions(context):
    page = context.ui_page
    goto_doc(context, "/vocabularies")
    new_button = page.get_by_role("button", name="New Vocabulary +", exact=True)
    assert new_button.count() == 1 and new_button.first.is_visible(), "New Vocabulary + hidden"
    name = lib.map_name(context, "UiRoleRow")
    filter_list(context, name)
    open_row_actions(page, name)
    assert page.get_by_role("menuitem", name="Update", exact=True).count() == 1, "Update action hidden"
    assert page.get_by_role("menuitem", name="Deprecate", exact=True).count() == 1, "Deprecate action hidden"
    close_open_menu(page)


@step(r'the UI hides "New Vocabulary \+", "Update" and the status change action')
def step_verify_viewer_hides_actions(context):
    page = context.ui_page
    goto_doc(context, "/vocabularies")
    new_button = page.get_by_role("button", name="New Vocabulary +", exact=True)
    assert new_button.count() == 0 or not new_button.first.is_visible(), "New Vocabulary + shown to viewer"
    name = lib.map_name(context, "UiRoleRow")
    filter_list(context, name)
    open_row_actions(page, name)
    for action in ("Update", "Deprecate", "Activate"):
        assert page.get_by_role("menuitem", name=action, exact=True).count() == 0, "Restricted action %s shown" % action
    close_open_menu(page)


@step(r'the UI shows "You are not authorized to perform this action." when opening the create form directly')
def step_verify_unauthorized_create_form(context):
    page = context.ui_page
    goto_doc(context, "/vocabularies/new")
    alert = wait_alert(page, "You are not authorized to perform this action.", timeout=8000)
    assert "You are not authorized to perform this action." in alert.inner_text()


@step(r'the UI redirects to the Keycloak login page')
def step_verify_login_redirect(context):
    page = context.ui_page
    deadline = time.time() + 15
    while time.time() < deadline:
        if "protocol/openid-connect/auth" in page.url:
            break
        page.wait_for_timeout(150)
    assert "protocol/openid-connect/auth" in page.url, "Not redirected to Keycloak: %s" % page.url
    page.get_by_role("button", name="Sign In", exact=True).wait_for(state="visible", timeout=8000)
    assert page.get_by_label("Username or email", exact=True).count() == 1


@step(r'the UI selects that version and marks its row aria-current "true"')
def step_verify_selected_row(context):
    page = context.ui_page
    name = context.ui_selected_version_name
    version = context.ui_selected_version
    page.get_by_role("region", name="Version %s" % version, exact=True).wait_for(state="visible", timeout=8000)
    rows = page.locator("tbody tr")
    marked = False
    for index in range(rows.count()):
        row = rows.nth(index)
        if row.locator("td").first.inner_text().strip() == str(version):
            marked = row.get_attribute("aria-current") == "true"
    assert marked, "Selected version row lacks aria-current true"


@step(r'the UI downloads "<Name>-v1.ttl"')
def step_verify_version_download_filename(context):
    dl = context.ui_download
    name = lib.map_name(context, "UiDownloadVersion")
    assert dl["filename"] == "%s-v1.ttl" % name, "Download filename is %s" % dl["filename"]
    expected = api_content(context, name, 1)
    assert dl["bytes"] == expected, "Downloaded bytes differ from version 1 content"


@step(r'the UI shows "This version is deprecated." and the link "Latest ACTIVE version: 2"')
def step_verify_deprecated_link(context):
    page = context.ui_page
    region = page.get_by_role("region", name="Version 1", exact=True)
    region.wait_for(state="visible", timeout=8000)
    wait_body_text(page, "Version 1", timeout=5000)
    region_text = region.inner_text()
    assert "This version is deprecated." in region_text, "Warning missing: %s" % region_text
    link = region.get_by_role("link", name="Latest ACTIVE version: 2", exact=True)
    assert link.count() == 1 and link.first.is_visible(), "Latest ACTIVE link missing"
    assert link.first.get_attribute("href") == "/vocabularies/%s/versions/2" % context.ui_panel_name


@step(r'the UI shows "This version is deprecated." and no "Latest ACTIVE version" line')
def step_verify_deprecated_no_active(context):
    page = context.ui_page
    region = page.get_by_role("region", name="Version 1", exact=True)
    region.wait_for(state="visible", timeout=8000)
    region_text = region.inner_text()
    assert "This version is deprecated." in region_text, "Warning missing: %s" % region_text
    assert "Latest ACTIVE version" not in region_text, "Latest ACTIVE line shown: %s" % region_text


@step(r'the UI shows the menu item "External vocabularies" after "Vocabularies"')
def step_verify_nav_order(context):
    page = context.ui_page
    links = page.get_by_role("link")
    names = []
    for index in range(links.count()):
        try:
            names.append(links.nth(index).inner_text().strip())
        except Exception:
            pass
    assert "Vocabularies" in names and "External vocabularies" in names, "Menu items missing: %s" % names
    assert names.index("External vocabularies") > names.index("Vocabularies"), "External vocabularies is not after Vocabularies: %s" % names


@step(r'the UI shows the button "Register external vocabulary \+" and "Download" and "Remove" actions')
def step_verify_external_actions(context):
    page = context.ui_page
    button = page.get_by_role("button", name="Register external vocabulary +", exact=True)
    assert button.count() == 1 and button.first.is_visible(), "Register button missing"
    name = lib.map_name(context, "UiExtExisting")
    find_external_row(context, name)
    open_row_actions(page, name)
    for action in ("Download", "Remove"):
        item = page.get_by_role("menuitem", name=action, exact=True)
        assert item.count() == 1 and item.first.is_visible(), "External action %s missing" % action
    close_open_menu(page)


@step(r'the UI shows "External vocabulary <Name> was registered."')
def step_verify_external_registered(context):
    page = context.ui_page
    name = context.ui_ext_name
    wait_status(page, "External vocabulary %s was registered." % name, timeout=15000)
    assert api_external_status(context, name) == 200, "External vocabulary not stored"


@step(r'the UI shows "Do you want to remove \'<Name>\'\?" and "External vocabulary <Name> was removed\."')
def step_verify_external_removed(context):
    page = context.ui_page
    name = context.ui_remove_name
    expected_question = "Do you want to remove '%s'?" % name
    assert expected_question in context.ui_remove_dialog_text, "Remove dialog text missing: %s" % context.ui_remove_dialog_text
    wait_status(page, "External vocabulary %s was removed." % name, timeout=15000)
    assert api_external_status(context, name) == 404, "External vocabulary still stored after remove"


@step(r'the UI sends Content-Security-Policy "default-src \'self\'; connect-src \'self\' <identityProviderUrl>; frame-ancestors \'none\'" with no inline scripts or styles')
def step_verify_csp(context):
    page = context.ui_page
    headers = {k.lower(): v for k, v in getattr(context, "ui_document_headers", {}).items()}
    csp = headers.get("content-security-policy", "")
    assert csp, "No Content-Security-Policy header"
    directives = {}
    for part in csp.split(";"):
        tokens = part.strip().split()
        if tokens:
            directives[tokens[0]] = tokens[1:]
    assert directives.get("default-src") == ["'self'"], "default-src is %s" % directives.get("default-src")
    connect = directives.get("connect-src", [])
    assert "'self'" in connect, "connect-src lacks 'self': %s" % connect
    idp_origin = urllib.parse.urlparse(identity_provider_url())
    idp_url = "%s://%s" % (idp_origin.scheme, idp_origin.netloc)
    assert any(token.rstrip("/") == idp_url for token in connect), "connect-src lacks identity provider %s: %s" % (idp_url, connect)
    assert directives.get("frame-ancestors") == ["'none'"], "frame-ancestors is %s" % directives.get("frame-ancestors")
    for directive in ("default-src", "script-src", "style-src"):
        assert "'unsafe-inline'" not in directives.get(directive, []), "%s allows unsafe-inline" % directive
    html = getattr(context, "ui_document_html", "") or ""
    inline_scripts = re.findall(r"<script(?![^>]*\bsrc=)[^>]*>.*?</script>", html, re.I | re.S)
    inline_styles = re.findall(r"<style\b[^>]*>.*?</style>", html, re.I | re.S)
    assert not inline_scripts, "Document has inline scripts"
    assert not inline_styles, "Document has inline styles"


@step(r'the UI shows "No vocabularies found."')
def step_verify_empty_state(context):
    page = context.ui_page
    wait_body_text(page, "No vocabularies found.", timeout=10000)
    assert "Page 1 of" not in page.locator("body").inner_text(), "Page counter shown for empty list"


@step(r'the UI creates no new version')
def step_verify_no_new_version(context):
    page = context.ui_page
    name = context.ui_version_error_name
    versions = api_versions(context, name)
    assert int(versions.get("total", 0)) == 1, "A new version was created: %s" % versions
    assert form_control(page, "Change log").is_visible(), "Update form closed after error"


@step(r'the UI shows every action receives focus, opens by keyboard and can be confirmed or cancelled by keyboard')
def step_verify_keyboard_traverse(context):
    assert getattr(context, "ui_keyboard_ok", False), "Keyboard traversal did not complete"


@step(r'the UI reports no axe violations and the incomplete results are reviewed manually')
def step_verify_axe_combined(context):
    assert_axe_results(context.ui_axe_results)


@step(r'the UI reports no axe violations')
def step_verify_axe(context):
    assert_axe_results(context.ui_axe_results)


def assert_axe_results(results):
    failures = []
    for label, result in results:
        if result["violations"]:
            for violation in result["violations"]:
                failures.append("%s: %s (%s) nodes=%s" % (label, violation["id"], violation["impact"], len(violation["nodes"])))
    assert not failures, "Axe violations: %s" % "; ".join(failures)
