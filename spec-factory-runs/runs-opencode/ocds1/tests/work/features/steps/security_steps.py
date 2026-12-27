import os
import time
from urllib.parse import parse_qs, urlsplit

from behave import then, when

from support.helpers import name, response_json


@when('I get a token for "{user}" from client "{client}" and URL "{url}"')
def token_from_client_and_url(context, user, client, url):
    token, _ = context.api.token(
        user,
        client_id=os.getenv(client, client),
        token_url=os.getenv(url, url),
    )
    context.token_override = token
    context.user = user


@when('I get a short-lived token for "{user}" and wait for it to expire')
def short_lived_token(context, user):
    token, expires_at = context.api.token(
        user,
        client_id=os.getenv("TOKEN_CLIENT_SHORT", "vocabulary-tests-short"),
    )
    context.token_override = token
    context.user = user
    time.sleep(max(0, expires_at - time.time() + 1))


@when('I get a token for "{user}" with not-before 60 seconds in the future')
def future_token(context, user):
    raise NotImplementedError("Requires TOKEN_CLIENT_FUTURE or a token minting endpoint with a future not-before claim")


@then("the external vocabulary list is sorted by name")
def external_list_sorted(context):
    names = []
    page = 1
    while True:
        response = context.api.request("GET", "/external-vocabularies", user="ga-viewer", params={"page": page, "pageSize": 100})
        assert response.status_code == 200, response.text
        body = response_json(response)
        names.extend(item["name"] for item in body.get("items", []))
        if page >= body.get("totalPages", 0):
            break
        page += 1
    assert names == sorted(names), names
    assert len(names) == len(set(names)), names


@when("I request the page beyond the last external vocabulary page")
def beyond_external_page(context):
    first = context.api.request("GET", "/external-vocabularies", user="ga-viewer", params={"page": 1, "pageSize": 100})
    assert first.status_code == 200, first.text
    body = response_json(first)
    context.external_baseline = body
    page = body.get("totalPages", 0) + 10
    context.response = context.api.request("GET", "/external-vocabularies", user="ga-viewer", params={"page": page, "pageSize": 100})
    context.external_beyond_page = page


@then("the external beyond-last page is empty and keeps the total")
def external_beyond_assertions(context):
    body = response_json(context.response)
    baseline = context.external_baseline
    assert context.response.status_code == 200, context.response.text
    assert body.get("items") == [], body
    assert body.get("total") == baseline.get("total"), (body, baseline)
    assert body.get("totalPages") == baseline.get("totalPages"), (body, baseline)
    assert body.get("page") == context.external_beyond_page, body
    if baseline.get("totalPages", 0) > 0:
        query = parse_qs(urlsplit(body.get("prev", "")).query)
        assert query.get("page") == [str(baseline["totalPages"])], body
    else:
        assert not body.get("prev"), body


@then('the external list contains vocabulary "{key}"')
def external_list_contains(context, key):
    page = 1
    found = False
    while True:
        response = context.api.request("GET", "/external-vocabularies", user="ga-viewer", params={"page": page, "pageSize": 100})
        assert response.status_code == 200, response.text
        body = response_json(response)
        found = found or any(item["name"] == name(context, key) for item in body.get("items", []))
        if page >= body.get("totalPages", 0):
            break
        page += 1
    assert found, name(context, key)
