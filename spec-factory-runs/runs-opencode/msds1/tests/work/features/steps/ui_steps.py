import json
import re
from urllib.parse import urlsplit

from behave import step
from playwright.sync_api import expect

from support.api_client import valid_turtle
from support.ui import (
    api_history_total,
    api_path,
    api_vocabulary_status,
    axe_check,
    button,
    choose_row_action,
    download_row,
    download_version,
    field,
    open_path,
    row,
    sign_in,
    stub_api,
    stub_problem,
    sub,
    table_names,
    upload,
    upload_request_file,
    upload_size,
    upload_valid,
    url,
    version_row,
    wait_for_names,
    wait_until,
)


def create_ui_version(context, name, version, description, changelog, content):
    name = sub(context, name)
    content = sub(context, content).encode()
    if version == 1:
        path = "/vocabularies"
        data = [("name", name), ("description", sub(context, description)), ("changelog", sub(context, changelog))]
    else:
        path = f"/vocabularies/{name}/versions"
        data = [("description", sub(context, description)), ("changelog", sub(context, changelog))]
    response = context.client.request(
        "POST",
        path,
        user="ga-admin",
        data=data,
        files=[("vocabularyFile", (f"version-{version}.ttl", content, "text/turtle"))],
    )
    assert response.status_code == 201, f"UI setup failed: {response.status_code} {response.text[:1000]}"
    assert response.json()["version"] == version, response.text
    context.ui_content[(name, version)] = content
    context.variables["lastCreated"] = name


def apply_filters(context):
    with context.page.expect_response(
        lambda response: response.request.method == "GET" and urlsplit(response.url).path == api_path(context, "/vocabularies"),
        timeout=context.ui_timeout,
    ):
        button(context, "Apply filters").click()


@step('a UI vocabulary "{name}" has version 1 with description "{description}", change log "{changelog}" and content')
def create_ui_vocabulary(context, name, description, changelog):
    create_ui_version(context, name, 1, description, changelog, context.text)


@step('UI version {version:d} of "{name}" has description "{description}", change log "{changelog}" and content')
def create_ui_next_version(context, version, name, description, changelog):
    create_ui_version(context, name, version, description, changelog, context.text)


@step('21 UI vocabularies exist with prefix "{prefix}"')
def create_ui_page_data(context, prefix):
    prefix = sub(context, prefix)
    for index in range(21):
        name = f"{prefix}{index:02d}"
        content = valid_turtle(context.run_id + name)
        response = context.client.request(
            "POST",
            "/vocabularies",
            user="ga-admin",
            data=[("name", name), ("description", f"Page {index}"), ("changelog", "Initial version.")],
            files=[("vocabularyFile", ("vocabulary.ttl", content, "text/turtle"))],
        )
        assert response.status_code == 201, response.text


@step('I am signed in to the UI as "{user}"')
def signed_in(context, user):
    sign_in(context, sub(context, user))


@step('I open the UI path "{path}"')
def open_ui(context, path):
    open_path(context, path)


@step('I filter the UI list by name "{name}"')
def filter_name(context, name):
    field(context, "Name contains").fill(sub(context, name))
    apply_filters(context)


@step('I select the UI vocabulary status "{status}" and apply the filters')
def filter_status(context, status):
    context.page.get_by_role("combobox", name="Vocabulary status", exact=True).select_option(label=sub(context, status))
    apply_filters(context)


@step('I filter the UI list by the creation date of "{name}"')
def filter_creation_date(context, name):
    name = sub(context, name)
    response = context.client.request("GET", f"/vocabularies/{name}", user="ga-admin")
    assert response.status_code == 200, response.text
    field(context, "Created on").fill(response.json()["creationDate"][:10])
    apply_filters(context)


@step('the UI list columns are "{columns}"')
def list_columns(context, columns):
    expected = [item.strip() for item in columns.split(",")]
    table = context.page.get_by_role("table").first
    expect(table).to_be_visible(timeout=context.ui_timeout)

    def headers():
        values = []
        for text in table.get_by_role("columnheader").all_inner_texts():
            values.append(re.sub(r"\s+", " ", text.replace("▲", "").replace("▼", "")).strip())
        return values

    wait_until(context, lambda: headers() == expected, f"list columns {expected}")


@step('the UI version columns are "{columns}"')
def version_columns(context, columns):
    expected = [item.strip() for item in columns.split(",")]
    table = context.page.get_by_role("table").first
    expect(table).to_be_visible(timeout=context.ui_timeout)

    def headers():
        return [re.sub(r"\s+", " ", text).strip() for text in table.get_by_role("columnheader").all_inner_texts()]

    wait_until(context, lambda: headers() == expected, f"version columns {expected}")


@step('the UI external columns are "{columns}"')
def external_columns(context, columns):
    expected = [item.strip() for item in columns.split(",")]
    table = context.page.get_by_role("table").first
    expect(table).to_be_visible(timeout=context.ui_timeout)
    wait_until(
        context,
        lambda: [re.sub(r"\s+", " ", text).strip() for text in table.get_by_role("columnheader").all_inner_texts()] == expected,
        f"external columns {expected}",
    )


@step('the UI row for "{name}" shows "{values}"')
def row_shows(context, name, values):
    expected = [sub(context, item.strip()) for item in values.split(",")]
    target = row(context, name)
    expect(target).to_be_visible(timeout=context.ui_timeout)
    wait_until(context, lambda: all(item in target.inner_text() for item in expected), f"row {name} with {expected}")


@step('the UI row dates for "{name}" use UTC format')
def row_dates(context, name):
    target = row(context, name)
    expect(target).to_be_visible(timeout=context.ui_timeout)
    pattern = re.compile(r"\d{4}-\d{2}-\d{2} \d{2}:\d{2} UTC")
    wait_until(context, lambda: len(pattern.findall(target.inner_text())) >= 2, "two UTC row dates")


@step('I open the UI row actions for "{name}"')
def open_row_actions(context, name):
    button(context, f"Actions for {name}").click()
    expect(context.page.get_by_role("menu")).to_be_visible(timeout=context.ui_timeout)


@step('the UI row actions are "{actions}"')
def row_actions(context, actions):
    expected = [item.strip() for item in actions.split(",")]
    wait_until(
        context,
        lambda: context.page.get_by_role("menuitem").all_inner_texts() == expected,
        f"row actions {expected}",
    )


@step('I choose the UI row action "{action}" for "{name}"')
def choose_action(context, action, name):
    choose_row_action(context, name, action)


@step('the UI table names are "{names}"')
def names_are(context, names):
    expected = [] if not names else names.split(",")
    wait_for_names(context, expected)


@step('I click the UI column "{name}"')
def click_column(context, name):
    context.page.get_by_role("button", name=sub(context, name), exact=True).click()


@step('the UI column "{name}" has sort "{direction}"')
def column_sort(context, name, direction):
    name = sub(context, name)
    header = context.page.get_by_role("columnheader").filter(
        has=context.page.get_by_role("button", name=name, exact=True)
    ).first
    expect(header).to_have_attribute("aria-sort", direction, timeout=context.ui_timeout)


@step('there are {count:d} UI table rows')
def table_row_count(context, count):
    table = context.page.get_by_role("table").first
    wait_until(context, lambda: len(table.get_by_role("row").all()) - 1 == count, f"{count} table rows", 15)


@step('I wait for a stable UI page')
def stable_page(context):
    previous = button(context, "Next page")

    def check():
        for _ in range(3):
            context.page.wait_for_timeout(150)
            if not button(context, "Previous page").is_enabled() or previous.is_enabled():
                return False
        return True

    wait_until(context, check, "a stable end-of-list page", 15)


@step('the UI button "{name}" is disabled')
def button_disabled(context, name):
    expect(button(context, name)).to_be_disabled(timeout=context.ui_timeout)


@step('the UI button "{name}" is enabled')
def button_enabled(context, name):
    expect(button(context, name)).to_be_enabled(timeout=context.ui_timeout)


@step('the UI button "{name}" is visible')
def button_visible(context, name):
    expect(button(context, name)).to_be_visible(timeout=context.ui_timeout)


@step('there is no UI button "{name}"')
def no_button(context, name):
    expect(button(context, name)).to_have_count(0, timeout=context.ui_timeout)


@step('I click the UI button "{name}"')
def click_button(context, name):
    button(context, name).click()


@step('the UI shows text "{text}"')
def shows_text(context, text):
    locator = context.page.get_by_text(sub(context, text), exact=False).first
    expect(locator).to_be_visible(timeout=context.ui_timeout)


@step('there is no UI page counter')
def no_page_counter(context):
    expect(context.page.get_by_text(re.compile(r"Page \d+ of \d+"))).to_have_count(0, timeout=context.ui_timeout)


@step('the UI path is "{path}"')
def path_is(context, path):
    expected = url(context, path)
    try:
        expect(context.page).to_have_url(expected, timeout=15000)
    except AssertionError as error:
        body = context.page.locator("main").inner_text()[:1500]
        raise AssertionError(f"Expected UI path {expected}, got {context.page.url}. Main text: {body}") from error


@step('the UI heading is "{name}"')
def heading_is(context, name):
    expect(context.page.get_by_role("heading", name=sub(context, name), exact=True)).to_be_visible(timeout=context.ui_timeout)


@step('the UI link "{name}" is visible')
def link_visible(context, name):
    expect(context.page.get_by_role("link", name=sub(context, name), exact=True)).to_be_visible(timeout=context.ui_timeout)


@step('I click the UI link "{name}"')
def click_link(context, name):
    context.page.get_by_role("link", name=sub(context, name), exact=True).click()


@step('I follow the UI region link "{name}" within "{region}"')
def click_region_link(context, name, region):
    target = context.page.get_by_role("region", name=sub(context, region), exact=True)
    target.get_by_role("link", name=sub(context, name), exact=True).click()


@step('the UI version order is "{versions}"')
def version_order(context, versions):
    expected = [item.strip() for item in versions.split(",")]
    table = context.page.get_by_role("table").first

    def actual():
        values = []
        for item in table.get_by_role("row").all()[1:]:
            cells = item.get_by_role("cell").all()
            if cells:
                values.append(cells[0].inner_text().strip())
        return values

    wait_until(context, lambda: actual() == expected, f"version order {expected}")


@step('UI version {version:d} of "{name}" shows "{values}"')
def version_shows(context, version, name, values):
    expected = [sub(context, item.strip()) for item in values.split(",")]
    target = version_row(context, name, version)
    expect(target).to_be_visible(timeout=context.ui_timeout)
    wait_until(context, lambda: all(item in target.inner_text() for item in expected), f"version {version} with {expected}")


@step('the UI region "{name}" is visible')
def region_visible(context, name):
    expect(context.page.get_by_role("region", name=sub(context, name), exact=True)).to_be_visible(timeout=context.ui_timeout)


@step('there is no UI region "{name}"')
def no_region(context, name):
    expect(context.page.get_by_role("region", name=sub(context, name), exact=True)).to_have_count(0, timeout=context.ui_timeout)


@step('the UI region "{name}" shows "{values}"')
def region_shows(context, name, values):
    region = context.page.get_by_role("region", name=sub(context, name), exact=True)
    expect(region).to_be_visible(timeout=context.ui_timeout)
    expected = [sub(context, item.strip()) for item in values.split(",")]
    wait_until(context, lambda: all(item in region.inner_text() for item in expected), f"region {name} with {expected}")


@step('the UI region "{name}" contains "{text}"')
def region_contains(context, name, text):
    region = context.page.get_by_role("region", name=sub(context, name), exact=True)
    expect(region).to_be_visible(timeout=context.ui_timeout)
    expect(region).to_contain_text(sub(context, text), timeout=context.ui_timeout)


@step('the UI region "{name}" does not contain "{text}"')
def region_not_contains(context, name, text):
    region = context.page.get_by_role("region", name=sub(context, name), exact=True)
    expect(region).to_be_visible(timeout=context.ui_timeout)
    expect(region).not_to_contain_text(sub(context, text), timeout=context.ui_timeout)


@step('the UI region "{name}" has link "{text}"')
def region_link(context, name, text):
    region = context.page.get_by_role("region", name=sub(context, name), exact=True)
    expect(region.get_by_role("link", name=sub(context, text), exact=True)).to_be_visible(timeout=context.ui_timeout)


@step('the UI selected row for version {version:d} has aria-current "{value}"')
def selected_row(context, version, value):
    target = version_row(context, "", version)
    expect(target).to_have_attribute("aria-current", value, timeout=context.ui_timeout)


@step('the UI region "{name}" has a UTC creation date')
def region_date(context, name):
    region = context.page.get_by_role("region", name=sub(context, name), exact=True)
    expect(region).to_be_visible(timeout=context.ui_timeout)
    wait_until(context, lambda: re.search(r"\d{4}-\d{2}-\d{2} \d{2}:\d{2} UTC", region.inner_text()), "UTC creation date")


@step('I download the UI row action "{action}" for "{name}"')
def download_action(context, action, name):
    download_row(context, name, action)


@step('I download UI version {version:d}')
def download_selected(context, version):
    download_version(context, version)


@step('the UI download is named "{name}"')
def download_name(context, name):
    assert context.ui_download["name"] == sub(context, name), context.ui_download["name"]


@step('the UI download contains the stored content of version {version:d} of "{name}"')
def download_content(context, version, name):
    key = (sub(context, name), version)
    assert context.ui_download["content"] == context.ui_content[key]


@step('the UI stored content of version {version:d} of "{name}" matches version 1')
def stored_content_matches(context, version, name):
    name = sub(context, name)
    response = context.client.request("GET", f"/content/{name}/versions/{version}", user="ga-admin")
    assert response.status_code == 200, response.text
    assert response.content == context.ui_content[(name, 1)]


@step('the UI row for "{name}" has warning "{text}"')
def row_warning(context, name, text):
    target = row(context, name)
    expect(target.get_by_role("img", name=sub(context, text), exact=True)).to_be_visible(timeout=context.ui_timeout)


@step('the UI status contains "{text}"')
def status_contains(context, text):
    locator = context.page.get_by_role("status").filter(has_text=sub(context, text)).first
    expect(locator).to_be_visible(timeout=context.ui_timeout)
    expect(locator).to_contain_text(sub(context, text), timeout=context.ui_timeout)


@step('the UI alert contains "{text}"')
def alert_contains(context, text):
    locator = context.page.get_by_role("alert").filter(has_text=sub(context, text)).first
    expect(locator).to_be_visible(timeout=context.ui_timeout)
    expect(locator).to_contain_text(sub(context, text), timeout=context.ui_timeout)


@step('the UI alert contains all of "{texts}"')
def alert_contains_all(context, texts):
    expected = [sub(context, item.strip()) for item in texts.split("|")]
    locator = context.page.get_by_role("alert")
    for text in expected:
        locator = locator.filter(has_text=text)
    expect(locator).to_be_visible(timeout=context.ui_timeout)
    expect(locator).to_contain_text(expected[-1], timeout=context.ui_timeout)


@step('there is {count:d} UI alert')
def alert_count(context, count):
    expect(context.page.get_by_role("alert")).to_have_count(count, timeout=context.ui_timeout)


@step('the UI API "{method}" "{path}" answers {status:d} with detail "{detail}"')
def api_problem(context, method, path, status, detail):
    stub_problem(context, method, path, status, detail)


@step('no UI API "{method}" request was sent')
def no_api_request(context, method):
    method = method.upper()
    assert not any(item["method"] == method for item in context.ui_api_calls), context.ui_api_calls


@step('the UI vocabulary "{name}" still has {count:d} {noun}')
def history_count(context, name, count, noun):
    assert noun in ("version", "versions")
    wait_until(context, lambda: api_history_total(context, name) == count, f"{count} stored versions", 15)


@step('the UI vocabulary "{name}" has status "{status}"')
def vocabulary_status(context, name, status):
    wait_until(context, lambda: api_vocabulary_status(context, name) == sub(context, status), f"stored status {status}")


@step('no UI vocabulary "{name}" exists')
def no_vocabulary(context, name):
    name = sub(context, name)
    response = context.client.request("GET", f"/vocabularies?name={name}", user="ga-admin")
    assert response.status_code == 200, response.text
    assert response.json()["total"] == 0, response.text


@step('the UI required fields are "{labels}"')
def required_fields(context, labels):
    for label in labels.split(","):
        target = field(context, label)
        expect(target).to_have_attribute("aria-required", "true", timeout=context.ui_timeout)
        expect(context.page.get_by_text(f"{label} *", exact=True).first).to_be_visible(timeout=context.ui_timeout)


@step('the UI has no field "{label}"')
def no_field(context, label):
    expect(field(context, label)).to_have_count(0, timeout=context.ui_timeout)


@step('I fill the UI field "{label}" with "{value}"')
def fill_field(context, label, value):
    field(context, label).fill(sub(context, value).replace("\\n", "\n"))


@step('the UI field "{label}" has value "{value}"')
def field_value(context, label, value):
    expect(field(context, label)).to_have_value(sub(context, value), timeout=context.ui_timeout)


@step('the UI field "{label}" is empty')
def field_empty(context, label):
    expect(field(context, label)).to_have_value("", timeout=context.ui_timeout)


@step('the UI fields "{labels}" have errors')
def fields_have_errors(context, labels):
    for label in labels.split(","):
        expect(field(context, label)).to_have_attribute("aria-invalid", "true", timeout=context.ui_timeout)


@step('the UI field "{label}" has an error')
def field_has_error(context, label):
    expect(field(context, label)).to_have_attribute("aria-invalid", "true", timeout=context.ui_timeout)


@step('the UI field "{label}" has focus')
def field_focus(context, label):
    expect(field(context, label)).to_be_focused(timeout=context.ui_timeout)


@step('I upload a valid UI Turtle file')
def valid_upload(context):
    upload_valid(context)
    expect(context.page.get_by_text("Syntax check passed.", exact=False).first).to_be_visible(timeout=context.ui_timeout)


@step('I upload the UI request file')
def request_upload(context):
    upload_request_file(context)
    wait_until(
        context,
        lambda: "Syntax check passed." in context.page.locator("main").inner_text()
        or "line " in context.page.locator("main").inner_text().lower()
        or "larger than 5 MB" in context.page.locator("main").inner_text()
        or field(context, "Vocabulary file").get_attribute("aria-invalid") == "true",
        "the browser upload check",
        15,
    )


@step('I upload a UI file of {size:d} bytes')
def sized_upload(context, size):
    upload_size(context, size)


@step('the UI syntax error mentions line "{line}"')
def syntax_line(context, line):
    locator = context.page.get_by_text(re.compile(rf"line\s+{re.escape(line)}\b", re.IGNORECASE)).first
    expect(locator).to_be_visible(timeout=context.ui_timeout)


@step('the UI dialog "{name}" is visible')
def dialog_visible(context, name):
    expect(context.page.get_by_role("dialog", name=sub(context, name), exact=True)).to_be_visible(timeout=context.ui_timeout)


@step('the UI dialog contains "{text}"')
def dialog_contains(context, text):
    locator = context.page.get_by_role("dialog").filter(has_text=sub(context, text)).first
    expect(locator).to_be_visible(timeout=context.ui_timeout)
    expect(locator).to_contain_text(sub(context, text), timeout=context.ui_timeout)


@step('there is no UI dialog')
def no_dialog(context):
    expect(context.page.get_by_role("dialog")).to_have_count(0, timeout=context.ui_timeout)


@step('I dismiss the UI dialog with "{method}"')
def dismiss_dialog(context, method):
    if method == "Escape":
        context.page.keyboard.press("Escape")
    else:
        button(context, method).click()


@step('the UI button "{name}" has focus')
def button_focus(context, name):
    expect(button(context, name)).to_be_focused(timeout=context.ui_timeout)


@step('I focus the UI button "{name}"')
def focus_button(context, name):
    button(context, name).focus()


@step('I focus the UI menu item "{name}"')
def focus_menu_item(context, name):
    context.page.get_by_role("menuitem", name=sub(context, name), exact=True).focus()


@step('I press the UI key "{key}"')
def press_key(context, key):
    context.page.keyboard.press(key)


@step('UI authentication is required')
def authentication_required(context):
    wait_until(context, lambda: "/protocol/openid-connect/auth" in context.page.url, "the authentication page", 15)
    expect(context.page.get_by_role("textbox", name="Username or email", exact=True)).to_be_visible(timeout=context.ui_timeout)


@step('I find the UI row for "{name}"')
def find_row(context, name):
    for _ in range(100):
        if row(context, name).count():
            return
        next_page = button(context, "Next page")
        if not next_page.is_enabled():
            break
        with context.page.expect_response(
            lambda response: response.request.method == "GET"
            and urlsplit(response.url).path == api_path(context, "/external-vocabularies"),
            timeout=context.ui_timeout,
        ):
            next_page.click()
        context.page.wait_for_load_state("networkidle")
    raise AssertionError(f"Could not find row {sub(context, name)} on any external vocabulary page")


@step('I click the UI row button "{name}" for "{row_name}"')
def click_row_button(context, name, row_name):
    row(context, row_name).get_by_role("button", name=sub(context, name), exact=True).click()


@step('the UI row button "{name}" for "{row_name}" is visible')
def row_button_visible(context, name, row_name):
    expect(row(context, row_name).get_by_role("button", name=sub(context, name), exact=True)).to_be_visible(timeout=context.ui_timeout)


@step('there is no UI row button "{name}" for "{row_name}"')
def no_row_button(context, name, row_name):
    expect(row(context, row_name).get_by_role("button", name=sub(context, name), exact=True)).to_have_count(0, timeout=context.ui_timeout)


@step('the UI external vocabulary "{name}" exists with namespace "{namespace}" and {count:d} aliases')
def external_exists(context, name, namespace, count):
    name = sub(context, name)
    namespace = sub(context, namespace)

    def check():
        response = context.client.request("GET", f"/external-vocabularies/{name}", user="ga-admin")
        if response.status_code != 200:
            return False
        body = response.json()
        return body.get("namespaceUri") == namespace and len(body.get("aliasUris", [])) == count

    wait_until(context, check, f"external vocabulary {name}", 15)


@step('the UI external vocabulary "{name}" does not exist')
def external_missing(context, name):
    name = sub(context, name)

    def check():
        response = context.client.request("GET", f"/external-vocabularies/{name}", user="ga-admin")
        return response.status_code == 404

    wait_until(context, check, f"external vocabulary {name} to be absent", 15)


@step('I run the axe accessibility check')
def run_axe(context):
    axe_check(context)
