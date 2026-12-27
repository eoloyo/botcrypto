import json
import os
import re
import time
from pathlib import Path
from urllib.parse import urlsplit

from behave import given, step, then, when
from playwright.sync_api import expect

from support.helpers import name, render


TIMEOUT = float(os.getenv("UI_TIMEOUT", "20"))
ROW_ACTIONS = {
    "View vocabulary details",
    "History",
    "Download vocabulary",
    "Update",
    "Deprecate",
    "Activate",
    "Download",
}


def ensure_ui(context):
    if hasattr(context, "ui_page"):
        return context.ui_page
    from playwright.sync_api import sync_playwright

    context.ui_playwright = sync_playwright().start()
    executable = os.getenv("PLAYWRIGHT_CHROMIUM_EXECUTABLE", "/opt/pw-browsers/chromium")
    context.ui_browser = context.ui_playwright.chromium.launch(
        executable_path=executable,
        args=["--no-sandbox"],
    )
    context.ui_browser_context = context.ui_browser.new_context(
        bypass_csp=True,
        accept_downloads=True,
    )
    context.ui_page = context.ui_browser_context.new_page()
    context.ui_page.set_default_timeout(TIMEOUT * 1000)
    context.ui_requests = []
    context.ui_request_mark = 0
    context.ui_stub_status = None
    context.ui_download = None
    context.ui_actions_for = None
    context.ui_response_headers = {}
    context.ui_page.on("request", lambda request: record_request(context, request))
    context.ui_page.on("response", lambda response: record_response(context, response))
    return context.ui_page


def ui_base(context):
    return os.getenv("UI_URL", "http://localhost:14433").rstrip("/")


def is_api_url(context, url):
    target = urlsplit(url)
    api = urlsplit(context.api.base_url)
    ui = urlsplit(ui_base(context))
    api_path = api.path.rstrip("/") + "/"
    return target.path.startswith(api_path) and target.netloc in {api.netloc, ui.netloc}


def record_request(context, request):
    if is_api_url(context, request.url):
        context.ui_requests.append({"method": request.method.upper(), "url": request.url})


def record_response(context, response):
    if response.request.resource_type == "document":
        context.ui_response_headers = dict(response.headers)


def write_requests_since_mark(context):
    return [
        request
        for request in context.ui_requests[context.ui_request_mark:]
        if request["method"] not in {"GET", "HEAD", "OPTIONS"}
    ]


def mark_requests(context):
    ensure_ui(context)
    context.ui_request_mark = len(context.ui_requests)


def visible(locator):
    return locator.filter(visible=True)


def text_locator(context, text, exact=False):
    return visible(ensure_ui(context).get_by_text(render(context, text), exact=exact))


def wait_for_text(context, text):
    locator = text_locator(context, text).first
    expect(locator).to_be_visible(timeout=TIMEOUT * 1000)
    return locator


def eventually(assertion, timeout=TIMEOUT):
    deadline = time.monotonic() + timeout
    last_error = None
    while time.monotonic() < deadline:
        try:
            return assertion()
        except Exception as exc:
            last_error = exc
            time.sleep(0.1)
    raise AssertionError(str(last_error))


def field_locator(context, field):
    pattern = re.compile(r"^" + re.escape(render(context, field)) + r"(?:\s*\*)?$")
    return ensure_ui(context).get_by_label(pattern)


def submit_button(context):
    return ensure_ui(context).get_by_role("button", name="Submit", exact=True)


def action_locators(context, action):
    page = ensure_ui(context)
    rendered = render(context, action)
    locators = [
        visible(page.get_by_role(role, name=rendered, exact=True))
        for role in ("button", "link")
    ]
    locators.append(visible(page.get_by_text(rendered, exact=True)))
    return locators


def find_action(context, action, timeout=TIMEOUT):
    def find():
        for locator in action_locators(context, action):
            if locator.count():
                return locator.first
        raise AssertionError("Action not visible: " + render(context, action))

    return eventually(find, timeout)


def open_route(context, route):
    page = ensure_ui(context)
    rendered = render(context, route)
    context.ui_actions_for = None
    context.ui_selected_version = None
    mark_requests(context)
    response = page.goto(ui_base(context) + rendered, wait_until="domcontentloaded", timeout=TIMEOUT * 1000)
    if response is not None:
        context.ui_response_headers = dict(response.headers)
        context.ui_document_status = response.status
    return response


def wait_for_route(context, route):
    rendered = render(context, route)
    page = ensure_ui(context)
    page.wait_for_url(
        lambda url: urlsplit(url).path == rendered,
        timeout=TIMEOUT * 1000,
    )
    assert urlsplit(page.url).path == rendered, page.url


def version_link(context, version, key=None):
    page = ensure_ui(context)
    link = page.get_by_role("link", name=str(version), exact=True)
    if key is not None:
        suffix = "/vocabularies/" + name(context, key) + "/versions/" + str(version)

        def find():
            for index in range(link.count()):
                candidate = link.nth(index)
                href = candidate.get_attribute("href") or ""
                if urlsplit(href).path.endswith(suffix):
                    return candidate
            raise AssertionError("No version link for " + suffix)

        return eventually(find)
    return link.first


def version_row(context, version, key):
    link = version_link(context, version, key)
    expect(link).to_be_visible(timeout=TIMEOUT * 1000)
    return link.locator("xpath=ancestor::tr[1]")


def selected_version(context):
    match = re.search(r"/versions/(\d+)$", urlsplit(ensure_ui(context).url).path)
    assert match, "The current route does not select a version: " + context.ui_page.url
    return match.group(1)


def selected_panel(context):
    version = getattr(context, "ui_selected_version", None) or selected_version(context)
    return visible(ensure_ui(context).get_by_role("region", name="Version " + str(version), exact=True))


def clean_header(value):
    return value.strip().strip("↑↓↕").strip()


def table_values(context, column):
    page = ensure_ui(context)
    headers = page.get_by_role("columnheader")
    expect(headers.first).to_be_visible(timeout=TIMEOUT * 1000)
    values = [clean_header(item) for item in headers.all_inner_texts()]
    assert column in values, (column, values)
    index = values.index(column)
    rows = page.get_by_role("row")

    def read():
        data = rows.evaluate_all(
            """(rows, index) => rows.filter(row => row.querySelector('td')).map(row => {
                const cell = row.cells[index];
                return cell ? cell.innerText.trim() : '';
            })""",
            index,
        )
        assert data, "No table rows"
        return data

    return read()


def assert_order(values, direction, numeric=False):
    converted = [int(re.search(r"\d+", value).group()) if numeric and re.search(r"\d+", value) else value for value in values]
    expected = sorted(converted, reverse=direction == "descending")
    assert converted == expected, (converted, expected)


def download_action(context, action, locator):
    page = ensure_ui(context)
    with page.expect_download(timeout=TIMEOUT * 1000) as info:
        locator.click()
    download = info.value
    path = download.path()
    context.ui_download = {
        "filename": download.suggested_filename,
        "content": Path(path).read_bytes() if path else b"",
    }


@given('a Governance Authority user is logged in to the UI as "{user}"')
def ui_login(context, user):
    page = ensure_ui(context)
    context.user = user
    response = page.goto(ui_base(context) + "/vocabularies", wait_until="domcontentloaded", timeout=TIMEOUT * 1000)
    password = page.locator('input[type="password"]:visible')
    if password.count() == 0:
        if response is not None and response.status >= 400:
            raise AssertionError(
                "UI login route returned HTTP " + str(response.status) + ": " + response.text()[:500]
            )
        page.wait_for_url(lambda url: "realms" in urlsplit(url).path, timeout=TIMEOUT * 1000)
    username_input = page.locator('input[type="text"]:visible').first
    password = page.locator('input[type="password"]:visible').first
    expect(username_input).to_be_visible(timeout=TIMEOUT * 1000)
    expect(password).to_be_visible(timeout=TIMEOUT * 1000)
    usernames = {
        "ga-admin": os.getenv("GA_ADMIN_USERNAME", "ga-admin"),
        "ga-viewer": os.getenv("GA_VIEWER_USERNAME", "ga-viewer"),
        "ga-norole": os.getenv("GA_NOROLE_USERNAME", "ga-norole"),
    }
    passwords = {
        "ga-admin": os.getenv("GA_ADMIN_PASSWORD", "Password1!"),
        "ga-viewer": os.getenv("GA_VIEWER_PASSWORD", "Password1!"),
        "ga-norole": os.getenv("GA_NOROLE_PASSWORD", "Password1!"),
    }
    username_input.fill(usernames.get(user, user))
    password.fill(passwords.get(user, "Password1!"))
    page.locator('button[type="submit"]:visible, input[type="submit"]:visible').first.click()
    ui_netloc = urlsplit(ui_base(context)).netloc
    page.wait_for_url(lambda url: urlsplit(url).netloc == ui_netloc, timeout=TIMEOUT * 1000)
    expect(page.get_by_role("columnheader", name="Name", exact=True)).to_be_visible(timeout=TIMEOUT * 1000)
    mark_requests(context)


@given("the user is on the Vocabulary list")
def ui_on_list(context):
    open_route(context, "/vocabularies")
    expect(ensure_ui(context).get_by_role("columnheader", name="Name", exact=True)).to_be_visible(timeout=TIMEOUT * 1000)


@given('the user is on the Vocabulary details for vocabulary "{key}"')
def ui_on_details(context, key):
    open_route(context, "/vocabularies/{key}")
    wait_for_text(context, name(context, key))


@given('the user is editing the new version form for vocabulary "{key}"')
def ui_editing_version(context, key):
    open_route(context, "/vocabularies/{key}/versions/new")
    expect(field_locator(context, "Description")).to_be_visible(timeout=TIMEOUT * 1000)


@given("a validation error has been detected")
def ui_validation_detected(context):
    expect(ensure_ui(context).get_by_role("region", name="Validation report", exact=True)).to_be_visible(timeout=TIMEOUT * 1000)


@given('the API returns status "{status}" for the next UI request')
def ui_stub_status(context, status):
    page = ensure_ui(context)
    context.ui_stub_status = int(status)
    if getattr(context, "ui_route_installed", False):
        return

    def stub(route):
        status_code = context.ui_stub_status
        if status_code is None or not is_api_url(context, route.request.url):
            route.continue_()
            return
        context.ui_stub_status = None
        titles = {404: "Not Found", 500: "Internal Server Error", 503: "Service Unavailable"}
        title = titles.get(status_code, "UI test stub")
        body = {"status": status_code, "title": title, "detail": title}
        route.fulfill(
            status=status_code,
            content_type="application/problem+json",
            body=json.dumps(body),
        )

    page.route("**/*", stub)
    context.ui_route_installed = True


@when('the user opens "{route}"')
def ui_open(context, route):
    open_route(context, route)


@step('the user chooses "{action}"')
def ui_choose(context, action):
    page = ensure_ui(context)
    rendered = render(context, action)
    mark_requests(context)
    if rendered.startswith("Name contains "):
        value = rendered[len("Name contains "):]
        field = field_locator(context, "Name contains")
        expect(field).to_be_visible(timeout=TIMEOUT * 1000)
        field.fill(value)
        return
    if rendered.startswith("Vocabulary status = "):
        value = rendered.split(" = ", 1)[1]
        field = field_locator(context, "Vocabulary status")
        expect(field).to_be_visible(timeout=TIMEOUT * 1000)
        tag = field.evaluate("element => element.tagName.toLowerCase()")
        if tag == "select":
            field.select_option(label=value)
        else:
            field.click()
            option = visible(page.get_by_text(value, exact=True))
            expect(option.first).to_be_visible(timeout=TIMEOUT * 1000)
            option.first.click()
        return
    if rendered.startswith("Actions for "):
        context.ui_actions_for = rendered
    locator = None
    try:
        locator = find_action(context, action, timeout=0.6)
    except AssertionError:
        if rendered in ROW_ACTIONS and context.ui_actions_for:
            find_action(context, context.ui_actions_for).click()
            locator = find_action(context, action)
        elif " for " in rendered:
            base, key = rendered.rsplit(" for ", 1)
            row = visible(page.get_by_role("row").filter(has_text=key))
            expect(row.first).to_be_visible(timeout=TIMEOUT * 1000)
            locator = visible(row.first.get_by_text(base, exact=True)).first
            expect(locator).to_be_visible(timeout=TIMEOUT * 1000)
        else:
            raise
    if rendered.startswith("Download") or rendered == "Download vocabulary":
        download_action(context, action, locator)
    else:
        locator.click()


@when('the user clicks "{action}"')
def ui_click(context, action):
    mark_requests(context)
    find_action(context, action).click()


@when("the user submits the form")
def ui_submit(context):
    mark_requests(context)
    button = submit_button(context)
    expect(button).to_be_visible(timeout=TIMEOUT * 1000)
    context.ui_submit_box = button.bounding_box()
    button.click()


@when('the user selects version "{version}" of vocabulary "{key}"')
def ui_select_version(context, version, key):
    mark_requests(context)
    context.ui_selected_version = str(version)
    version_link(context, version, key).click()


@when("the user uploads this vocabulary content")
def ui_upload(context):
    mark_requests(context)
    content = render(context, context.text).encode()
    field_locator(context, "Vocabulary file").set_input_files(
        {"name": "vocabulary.ttl", "mimeType": "text/turtle", "buffer": content}
    )


@when("an error occurs while loading the vocabulary list")
def ui_list_error(context):
    open_route(context, "/vocabularies")


@when('the user attempts to open "{route}"')
def ui_attempt_open(context, route):
    open_route(context, route)


@then('the UI shows "{text}"')
def ui_shows(context, text):
    wait_for_text(context, text)


@then('the UI does not show "{text}"')
def ui_not_shows(context, text):
    ensure_ui(context).wait_for_timeout(250)
    expect(text_locator(context, text)).to_have_count(0, timeout=TIMEOUT * 1000)


@then('the UI shows vocabulary "{key}" with status "{status}"')
def ui_shows_vocabulary(context, key, status):
    row = visible(ensure_ui(context).get_by_role("row").filter(has_text=name(context, key)))
    expect(row.first).to_be_visible(timeout=TIMEOUT * 1000)
    expect(row.first).to_contain_text(render(context, status), timeout=TIMEOUT * 1000)


@then('the UI shows version "{version}" of vocabulary "{key}"')
def ui_shows_version(context, version, key):
    expect(version_row(context, version, key)).to_be_visible(timeout=TIMEOUT * 1000)


@then('the user can download version "{version}" of vocabulary "{key}"')
def ui_can_download(context, version, key):
    assert context.ui_download is not None, "No download was triggered"
    route = urlsplit(ensure_ui(context).url).path
    explicit = re.search(r"/versions/\d+$", route)
    suffix = "-v" + str(version) + ".ttl" if explicit else ".ttl"
    expected = name(context, key) + suffix
    assert context.ui_download["filename"] == expected, context.ui_download["filename"]


@then('the user is redirected to "{route}"')
def ui_redirected(context, route):
    wait_for_route(context, route)


@then('the form contains the field "{field}"')
def ui_form_contains(context, field):
    expect(field_locator(context, field)).to_have_count(1, timeout=TIMEOUT * 1000)


@then('the form does not contain the field "{field}"')
def ui_form_not_contains(context, field):
    expect(field_locator(context, field)).to_have_count(0, timeout=TIMEOUT * 1000)


@then('the field "{field}" has an error')
def ui_field_error(context, field):
    field = field_locator(context, field).first
    expect(field).to_be_attached(timeout=TIMEOUT * 1000)

    def check():
        texts = field.evaluate(
            """element => {
                const texts = [];
                let current = element.parentElement;
                for (let index = 0; current && index < 4; index++, current = current.parentElement) {
                    texts.push(current.innerText || '');
                }
                return texts;
            }"""
        )
        labels = ["Name", "Description", "Change log", "Vocabulary file", "Namespace URI", "Alias URIs", "Submit", "Cancel"]
        for text in texts:
            residue = text
            for label in labels:
                residue = residue.replace(label, "")
            residue = residue.replace("*", "").strip()
            if residue and len(residue) < 500:
                return True
        raise AssertionError("No field error text near the field")

    eventually(check)


@then("the Submit button is disabled")
def ui_submit_disabled(context):
    expect(submit_button(context)).to_be_disabled(timeout=TIMEOUT * 1000)


@then("the Submit button is enabled")
def ui_submit_enabled(context):
    expect(submit_button(context)).to_be_enabled(timeout=TIMEOUT * 1000)


@then('the focus is on "{field}"')
def ui_focus(context, field):
    expect(field_locator(context, field)).to_be_focused(timeout=TIMEOUT * 1000)


@then("the UI displays a validation report")
def ui_validation_report(context):
    expect(ensure_ui(context).get_by_role("region", name="Validation report", exact=True)).to_be_visible(timeout=TIMEOUT * 1000)


@then('the UI displays a deprecation warning for vocabulary "{key}"')
def ui_deprecation_warning(context, key):
    wait_for_text(context, "This vocabulary is deprecated. Its use is discouraged.")


@then("the user is prompted to authenticate")
def ui_authenticate(context):
    page = ensure_ui(context)
    if getattr(context, "ui_document_status", 0) >= 400:
        raise AssertionError("UI route returned HTTP " + str(context.ui_document_status) + " instead of the Keycloak login")
    token_path = urlsplit(os.getenv("TOKEN_URL", "http://localhost:18193/realms/simpl/protocol/openid-connect/token")).path
    realm = token_path.split("/protocol/", 1)[0]
    page.wait_for_url(lambda url: realm in urlsplit(url).path, timeout=TIMEOUT * 1000)
    expect(page.locator('input[type="password"]:visible')).to_be_visible(timeout=TIMEOUT * 1000)


@then('the download contains the content of version "{version}" of vocabulary "{key}"')
def ui_download_content(context, version, key):
    assert context.ui_download is not None, "No download was triggered"
    assert context.ui_download["content"] == context.uploads[(key, int(version))], "Downloaded bytes differ"


@then('the UI has no accessibility violations on "{route}"')
def ui_accessibility(context, route):
    page = ensure_ui(context)
    axe_path = Path(__file__).resolve().parents[2] / "node_modules" / "axe-core" / "axe.min.js"
    page.add_script_tag(path=str(axe_path))
    result = page.evaluate(
        """async () => await axe.run(document, {
            runOnly: {type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']}
        })"""
    )
    violations = [
        {
            "id": item["id"],
            "impact": item.get("impact"),
            "description": item.get("description"),
            "nodes": [
                {"target": node.get("target"), "failureSummary": node.get("failureSummary")}
                for node in item.get("nodes", [])
            ],
        }
        for item in result["violations"]
    ]
    report_path = Path(__file__).resolve().parents[2] / "reports" / "ui-accessibility.json"
    report_path.parent.mkdir(parents=True, exist_ok=True)
    reports = json.loads(report_path.read_text()) if report_path.exists() else []
    reports = [item for item in reports if item.get("route") != render(context, route)]
    reports.append({"route": render(context, route), "violations": violations})
    report_path.write_text(json.dumps(reports, indent=2) + "\n")
    assert not violations, json.dumps(violations, indent=2)


@then('the vocabulary rows are ordered by "{column}" "{direction}"')
def ui_row_order(context, column, direction):
    eventually(lambda: assert_order(table_values(context, render(context, column)), render(context, direction)))


@then('the version rows are ordered by "{column}" "{direction}"')
def ui_version_order(context, column, direction):
    eventually(
        lambda: assert_order(
            table_values(context, render(context, column)),
            render(context, direction),
            numeric=render(context, column) == "Version",
        )
    )


@then('the UI shows the columns "{columns}"')
def ui_columns(context, columns):
    expected = [render(context, item) for item in columns.split("|")]

    def check():
        actual = [clean_header(item) for item in ensure_ui(context).get_by_role("columnheader").all_inner_texts()]
        assert actual == expected, (actual, expected)

    eventually(check)


@then('the UI shows a link "{text}" to "{route}"')
def ui_link(context, text, route):
    link = visible(ensure_ui(context).get_by_role("link", name=render(context, text), exact=True))
    expect(link).to_be_visible(timeout=TIMEOUT * 1000)
    expected = render(context, route)
    expect(link.first).to_have_attribute("href", re.compile(re.escape(expected) + r"$"), timeout=TIMEOUT * 1000)


@then('the dialog "{title}" is shown')
def ui_dialog_shown(context, title):
    expect(ensure_ui(context).get_by_role("dialog", name=render(context, title), exact=True)).to_be_visible(timeout=TIMEOUT * 1000)


@then('the dialog "{title}" is not shown')
def ui_dialog_not_shown(context, title):
    expect(visible(ensure_ui(context).get_by_role("dialog", name=render(context, title), exact=True))).to_have_count(0, timeout=TIMEOUT * 1000)


@then("no API request was sent")
def ui_no_request(context):
    assert write_requests_since_mark(context) == [], write_requests_since_mark(context)


@then("the API request was sent once")
def ui_one_request(context):
    def check():
        requests = write_requests_since_mark(context)
        assert len(requests) == 1, requests

    eventually(check)


@then('there is one alert containing "{text}"')
def ui_one_alert(context, text):
    alert = visible(ensure_ui(context).get_by_role("alert").filter(has_text=render(context, text)))
    expect(alert).to_have_count(1, timeout=TIMEOUT * 1000)
    expect(alert.first).to_be_visible(timeout=TIMEOUT * 1000)


@then('the required field "{field}" has a visible star and aria-required')
def ui_required(context, field):
    rendered = render(context, field)
    expect(field_locator(context, field)).to_have_attribute("aria-required", "true", timeout=TIMEOUT * 1000)
    star = visible(ensure_ui(context).get_by_text(re.compile(r"^" + re.escape(rendered) + r"\s*\*$")))
    expect(star.first).to_be_visible(timeout=TIMEOUT * 1000)


@then('the selected version row has aria-current="true"')
def ui_aria_current(context):
    row = visible(ensure_ui(context).locator('tr[aria-current="true"]'))
    expect(row).to_have_count(1, timeout=TIMEOUT * 1000)
    expect(row.first).to_be_visible(timeout=TIMEOUT * 1000)


@then('the sort column "{column}" has aria-sort="{value}"')
def ui_aria_sort(context, column, value):
    page = ensure_ui(context)
    header = page.get_by_role("columnheader").filter(
        has=page.get_by_role("button", name=render(context, column), exact=True)
    )
    expect(header).to_have_attribute("aria-sort", render(context, value), timeout=TIMEOUT * 1000)


@then("the UI shows dates in UTC format")
def ui_dates(context):
    dates = visible(ensure_ui(context).get_by_text(re.compile(r"\d{4}-\d{2}-\d{2} \d{2}:\d{2} UTC")))
    expect(dates.first).to_be_visible(timeout=TIMEOUT * 1000)


@then("every action is reachable by keyboard")
def ui_keyboard(context):
    page = ensure_ui(context)
    count = page.evaluate(
        """() => {
            const elements = Array.from(document.querySelectorAll('a[href], button, input, select, textarea, [tabindex]'));
            window.__uiKeyboardCandidates = elements.filter(element => {
                if (element.disabled || element.tabIndex < 0 || element.type === 'hidden') return false;
                const style = getComputedStyle(element);
                return style.visibility !== 'hidden' && style.display !== 'none' && (element.getClientRects().length > 0 || element.type === 'file');
            });
            if (document.activeElement) document.activeElement.blur();
            return window.__uiKeyboardCandidates.length;
        }"""
    )
    reached = set()
    for _ in range(max(20, count * 3 + 10)):
        page.keyboard.press("Tab")
        index = page.evaluate("() => window.__uiKeyboardCandidates.indexOf(document.activeElement)")
        if index >= 0:
            reached.add(index)
        if reached == set(range(count)):
            break
    missing = sorted(set(range(count)) - reached)
    assert not missing, "Actions not reached by Tab: " + str(missing)
    menus = page.get_by_role("button", name=re.compile(r"^Actions for "))
    for index in range(menus.count()):
        menu = menus.nth(index)
        if not menu.is_visible():
            continue
        menu.focus()
        page.keyboard.press("Enter")
        count = page.evaluate(
            """names => {
                const elements = Array.from(document.querySelectorAll('a, button, [tabindex]'));
                window.__uiMenuCandidates = elements.filter(element => {
                    const style = getComputedStyle(element);
                    return names.includes((element.innerText || '').trim()) &&
                        style.visibility !== 'hidden' && style.display !== 'none' &&
                        element.getClientRects().length > 0 && !element.disabled && element.tabIndex >= 0;
                });
                return window.__uiMenuCandidates.length;
            }""",
            sorted(ROW_ACTIONS),
        )
        assert count > 0, "No decided row actions appeared after keyboard opening the menu"
        reached = set()
        for _ in range(max(10, count * 3)):
            page.keyboard.press("Tab")
            item_index = page.evaluate("() => window.__uiMenuCandidates.indexOf(document.activeElement)")
            if item_index >= 0:
                reached.add(item_index)
            if reached == set(range(count)):
                break
        assert reached == set(range(count)), "Menu actions not reached by Tab: " + str(sorted(set(range(count)) - reached))
        page.keyboard.press("Escape")


@then('the element with role "{role}" has accessible name "{text}"')
def ui_role_name(context, role, text):
    element = visible(ensure_ui(context).get_by_role(render(context, role), name=render(context, text), exact=True))
    expect(element.first).to_be_visible(timeout=TIMEOUT * 1000)


@then('the response header "{header}" contains "{value}"')
def ui_response_header(context, header, value):
    actual = context.ui_response_headers.get(render(context, header).lower(), "")
    assert render(context, value) in actual, (header, actual)


@when('the user presses Escape')
def ui_escape(context):
    mark_requests(context)
    ensure_ui(context).keyboard.press("Escape")
    ensure_ui(context).wait_for_timeout(250)


@when('the user enters "{value}" in "{field}"')
def ui_enter(context, value, field):
    mark_requests(context)
    locator = field_locator(context, field)
    expect(locator).to_be_visible(timeout=TIMEOUT * 1000)
    locator.fill(render(context, value))


@when("the user uploads a file larger than 5 MB")
def ui_large_file(context):
    mark_requests(context)
    field_locator(context, "Vocabulary file").set_input_files(
        {
            "name": "large.ttl",
            "mimeType": "text/turtle",
            "buffer": b"x" * (5 * 1024 * 1024 + 1),
        }
    )


@then("a confirmation dialog is shown")
def ui_confirmation(context):
    expect(visible(ensure_ui(context).get_by_role("dialog"))).to_be_visible(timeout=TIMEOUT * 1000)


@then('the UI shows a warning icon with accessible name "{text}"')
def ui_warning_icon(context, text):
    icon = visible(ensure_ui(context).get_by_label(render(context, text), exact=True))
    expect(icon.first).to_be_visible(timeout=TIMEOUT * 1000)


@then("the Submit button does not move when field errors appear")
def ui_submit_static(context):
    ui_field_error(context, "Name")
    button = submit_button(context)
    expect(button).to_be_visible(timeout=TIMEOUT * 1000)
    before = context.ui_submit_box
    after = button.bounding_box()
    assert before is not None and after is not None
    assert abs(before["x"] - after["x"]) <= 1 and abs(before["y"] - after["y"]) <= 1, (before, after)


@then('the form still contains the value "{value}"')
def ui_form_value(context, value):
    rendered = render(context, value)

    def check():
        values = ensure_ui(context).locator("input, textarea").evaluate_all("elements => elements.map(element => element.value)")
        assert rendered in values, values

    eventually(check)


@then('the user remains on "{route}"')
def ui_remains(context, route):
    wait_for_route(context, route)


@then('the UI shows "{count}" vocabulary rows')
def ui_vocabulary_row_count(context, count):
    rows = ensure_ui(context).get_by_role("row").filter(has=ensure_ui(context).get_by_role("cell"))
    expect(rows).to_have_count(int(count), timeout=TIMEOUT * 1000)


@then('the selected version panel shows status "{status}"')
def ui_selected_version_status(context, status):
    panel = selected_panel(context)
    expect(panel.first).to_be_visible(timeout=TIMEOUT * 1000)
    expect(panel.first).to_contain_text(render(context, status), timeout=TIMEOUT * 1000)


@then('the selected version panel shows description "{description}"')
def ui_selected_version_description(context, description):
    panel = selected_panel(context)
    expect(panel.first).to_contain_text(render(context, description), timeout=TIMEOUT * 1000)


@then('the Content-Security-Policy allows connections to itself and "{origin}"')
def ui_csp_connections(context, origin):
    csp = context.ui_response_headers.get("content-security-policy", "")
    directives = {part.split()[0]: part.split()[1:] for part in csp.split(";") if part.strip()}
    connections = directives.get("connect-src", [])
    assert "'self'" in connections, csp
    assert render(context, origin) in connections, csp


@then("the Content-Security-Policy allows no inline scripts or styles")
def ui_csp_no_inline(context):
    csp = context.ui_response_headers.get("content-security-policy", "")
    directives = {part.split()[0]: part.split()[1:] for part in csp.split(";") if part.strip()}
    for directive in ("script-src", "style-src"):
        values = directives.get(directive, directives.get("default-src", []))
        assert "'self'" in values, (directive, csp)
        assert "'unsafe-inline'" not in values, (directive, csp)


@then('the download contains the content of external vocabulary "{key}"')
def ui_download_external_content(context, key):
    assert context.ui_download is not None, "No download was triggered"
    assert context.ui_download["content"] == context.external[key]["content"], "Downloaded bytes differ"


@then("the UI has no manual publication action")
def ui_no_publication_action(context):
    page = ensure_ui(context)
    actions = visible(page.get_by_role("button", name=re.compile(r"publish|approve|review", re.I)))
    links = visible(page.get_by_role("link", name=re.compile(r"publish|approve|review", re.I)))
    expect(actions).to_have_count(0, timeout=TIMEOUT * 1000)
    expect(links).to_have_count(0, timeout=TIMEOUT * 1000)
