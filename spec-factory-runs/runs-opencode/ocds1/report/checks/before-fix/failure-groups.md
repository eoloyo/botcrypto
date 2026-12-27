## Failure groups (83 failed scenarios, 13 distinct causes)

Grouped by the normalised message of the first failed step (pipeline/failure_groups.py). Scenarios in one group most likely share one cause: look for that cause first, in the build or the stack, before fixing scenarios one by one.

1. **61 scenarios**: `<!-- a padd`
   - failed step: Given a Governance Authority user is logged in to the UI as "ga-admin" (39); Given a Governance Authority user is logged in to the UI as "ga-viewer" (22)
   - in 2 features, for example: File upload runs the decided browser syntax check; Creation submit runs server semantic validation after browser syntax passes
2. **5 scenarios**: `http.client.IncompleteRead: IncompleteRead(<n> bytes read, 209 more expected)`
   - failed step: When I send "HEAD" to "/vocabularies" as "none" (1); When I send "HEAD" to "/vocabularies/{A}/versions" as "ga-admin" (1); When I send "HEAD" to "/content/{A}" as "ga-admin" (1)
   - in 1 features, for example: A known undeclared method gets 405 and Allow before authentication -- @1.3 ; HEAD and OPTIONS get 405 on other declared paths -- @1.1 
3. **4 scenarios**: `Assertion Failed: {'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/invalidInput.html', 'title': 'Invalid input', 'detail': 'Duplicate preferred label for the same language', 'in': 'body', 'name': 'vocabularyFile', 'l`
   - failed step: And the problem has an issue with in "body", name "vocabularyFile" and location "resource '<{namespace:A}s0>', language 'none'" (2); And the issue location is "resource '<{namespace:A}s>', language 'en'" (1); And the issue location is "resource '<{namespace:A}s>', language 'none'" (1)
   - in 1 features, for example: S4 compares language tags case-insensitively; S4 treats two untagged labels as one language
4. **3 scenarios**: `Assertion Failed: {'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/invalidInput.html', 'title': 'Invalid input', 'detail': 'Literal value for object property', 'in': 'body', 'name': 'vocabularyFile', 'location': 'sta`
   - failed step: And the issue location is "statement '<{namespace:A}s> <{namespace:A}p> {dq}literal{dq}>'" (1); And the issue location is "statement '<{contentBase}/content/{A}/versions/1#s> <{contentBase}/content/{A}/versions/1#p> {dq}literal{dq}>'" (1); And the issue location is "statement '<{contentBase}/content/{Source}/versions/2#s> <{contentBase}/content/{Source}/versions/2#p> {dq}literal{dq}>'" (1)
   - in 1 features, for example: S1 rejects a literal for an object property with an N-Triples location; Relative IRIs resolve against the new version content URL for validation
5. **2 scenarios**: `Assertion Failed: {'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/invalidInput.html', 'title': 'Invalid input', 'detail': 'Resource value for datatype property', 'in': 'body', 'name': 'vocabularyFile', 'location': "`
   - failed step: And the issue location is "statement '<{namespace:A}s> <{namespace:A}p> _:blank>'" (1); And the issue location is "statement '<{namespace:A}s> <{namespace:A}p> []>'" (1)
   - in 1 features, for example: S2 writes a labelled blank node in its location; S2 writes an anonymous blank node as empty brackets
6. **1 scenarios**: `Assertion Failed: (400, '{"type":"urn:problem-type:belgif:badRequest","href":"https://www.belgif.be/specification/rest/api-guide/problems/badRequest.html","title":"Bad Request","status":400,"detail":"The input message is incorrect","instance":"urn:uuid:<uuid>","issues":`
   - failed step: Given an external vocabulary "E" with namespace "https://example.com/{run}/lifecycle#" (1)
   - in 1 features, for example: External registration and removal change only later reference warnings
7. **1 scenarios**: `http.client.IncompleteRead: IncompleteRead(<n> bytes read, 180 more expected)`
   - failed step: When I send "HEAD" to "/not-a-real-operation" as "none" (1)
   - in 1 features, for example: HEAD and OPTIONS on an unknown path follow unknown-path authentication -- @1.1 
8. **1 scenarios**: `http.client.IncompleteRead: IncompleteRead(<n> bytes read, 292 more expected)`
   - failed step: When I send "HEAD" to "/not-a-real-operation" as "ga-admin" (1)
   - in 1 features, for example: HEAD and OPTIONS on an unknown path follow unknown-path authentication -- @1.2 
9. **1 scenarios**: `Assertion Failed: {'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/invalidInput.html', 'title': 'Invalid input', 'detail': 'Property declared as both object and datatype property', 'in': 'body', 'name': 'vocabularyFi`
   - failed step: And the issue location is "resource '<{namespace:A}p>'" (1)
   - in 1 features, for example: S3 reports one issue for a property declared as both types
10. **1 scenarios**: `Assertion Failed: {'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/invalidInput.html', 'title': 'Invalid input', 'detail': 'Resource is an instance of disjoint classes', 'in': 'body', 'name': 'vocabularyFile', 'locat`
   - failed step: And the issue location is "resource '<{namespace:A}s>'" (1)
   - in 1 features, for example: S5 reports one issue per resource for any number of disjoint pairs
11. **1 scenarios**: `Assertion Failed: (201, '{"href":"/vocabularies/Vm57646c43741bA/versions/<n>","contentHref":"https://authority.example/vocabulary-manager/content/Vm57646c43741bA/versions/<n>","latestVersionHref":"/vocabularies/Vm57646c43741bA/versions/<n>","name":"Vm57646c43741bA","version":<n>,"description":"A description`
   - failed step: Then the response status is "415" (1)
   - in 1 features, for example: A vocabulary file part with a non-Turtle media type gets 415
12. **1 scenarios**: `Assertion Failed: (500, '{"type":"urn:problem-type:belgif:internalServerError","href":"https://www.belgif.be/specification/rest/api-guide/problems/internalServerError.html","title":"Internal Server Error","status":500,"detail":"Internal Server Error","instance":"urn:uuid:ceea6a96-10ae-<n>-81a8-b940`
   - failed step: Then the response status is "200" (1)
   - in 1 features, for example: The maximum int32 page number returns an empty page with prev on the last page
13. **1 scenarios**: `Assertion Failed: UI route returned HTTP 403 instead of the Keycloak login`
   - failed step: Then the user is prompted to authenticate (1)
   - in 1 features, for example: An anonymous user is prompted to authenticate
