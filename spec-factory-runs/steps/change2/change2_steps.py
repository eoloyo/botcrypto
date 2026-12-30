"""Step of change 2 that the locked suite did not have."""
from concurrent.futures import ThreadPoolExecutor

from behave import step

from support.api_client import valid_turtle


@step('{count:d} times, deprecating "{vocabulary_name}" while its version 1 is made ACTIVE leaves every version DEPRECATED')
def deprecate_while_activating(context, count, vocabulary_name):
    client = context.client
    base = vocabulary_name.replace("{run}", context.run_id)
    client.get_token("ga-admin")
    for turn in range(count):
        path = f"/vocabularies/{base}{chr(65 + turn)}"
        for number in (1, 2):
            fields = [("description", f"Text {number}"), ("changelog", f"Change {number}")]
            made = client.request("POST", "/vocabularies" if number == 1 else f"{path}/versions", user="ga-admin",
                                  data=fields + ([("name", path.rsplit("/", 1)[1])] if number == 1 else []),
                                  files=[("vocabularyFile", ("vocabulary.ttl", valid_turtle(f"{base}{turn}{number}"), "text/turtle"))])
            assert made.status_code == 201, made.text[:500]
        with ThreadPoolExecutor(2) as pool:
            whole = pool.submit(client.request, "PATCH", path, user="ga-admin", json_body={"status": "DEPRECATED"})
            one = pool.submit(client.request, "PATCH", f"{path}/versions/1", user="ga-admin", json_body={"status": "ACTIVE"})
            whole, one = whole.result(), one.result()
        assert whole.status_code == 200, whole.text[:500]
        assert one.status_code in (200, 409), one.text[:500]
        assert client.request("GET", path, user="ga-admin").json()["status"] == "DEPRECATED"
        items = client.request("GET", f"{path}/versions?pageSize=100", user="ga-admin").json()["items"]
        assert [item["status"] for item in items] == ["DEPRECATED"] * 2, (one.status_code, items)
