"""Steps of change 1 that the locked suite did not have."""
from behave import step
from playwright.sync_api import expect

from support.ui import sub


@step('the vocabulary PATCH changed the vocabulary date and only the status and date of version {version:d}')
def patch_changed_one_version(context, version):
    vocabulary_name = context.recorded_vocabulary["name"]
    vocabulary = context.client.request("GET", f"/vocabularies/{vocabulary_name}", user="ga-admin").json()
    history = context.client.request("GET", f"/vocabularies/{vocabulary_name}/versions?pageSize=100", user="ga-admin").json()["items"]
    assert vocabulary["lastUpdateDate"] != context.recorded_vocabulary["lastUpdateDate"], vocabulary
    assert vocabulary["lastUpdateDate"] == context.response.json()["lastUpdateDate"], vocabulary
    assert len(history) == len(context.recorded_history), history
    for old, new in zip(context.recorded_history, history):
        if new["version"] == version:
            assert new["status"] != old["status"], new
            assert new["lastUpdateDate"] == vocabulary["lastUpdateDate"], new
            old, new = ({key: value for key, value in item.items() if key not in ("status", "lastUpdateDate")} for item in (old, new))
        assert new == old, (old, new)


@step('I send a create for "{vocabulary_name}" with a blank change log')
def create_blank_changelog(context, vocabulary_name):
    # a table cell cannot hold spaces only, so the field is sent from here
    vocabulary_name = sub(context, vocabulary_name)
    context.response = context.client.request(
        "POST", "/vocabularies", user=context.user,
        data=[("name", vocabulary_name), ("description", "Blank change log"), ("changelog", "   ")],
        files=[("vocabularyFile", ("vocabulary.ttl", context.request_file, "text/turtle"))])


@step('the UI does not show text "{text}"')
def shows_no_text(context, text):
    expect(context.page.get_by_text(sub(context, text), exact=False)).to_have_count(0, timeout=context.ui_timeout)
