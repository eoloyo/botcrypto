## Failure groups (13 failed scenarios, 13 distinct causes)

Grouped by the normalised message of the first failed step (pipeline/failure_groups.py). Scenarios in one group most likely share one cause: look for that cause first, in the build or the stack, before fixing scenarios one by one.

1. **1 scenarios**: `Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:schemaViolation', 'title': "Input isn't valid with respect to schema", 'detail': "Form field 'unknown' is not supported.", 'in': 'body', 'name': 'unknown'}]`
   - failed step: And the response has one issue in "body" named "body" (1)
   - in 1 features, for example: More than 64 parts returns one body issue before unknown-field checks
2. **1 scenarios**: `Assertion Failed: [201, 201, 201, 201, 201]`
   - failed step: Then exactly one parallel response has status 503 (1)
   - in 1 features, for example: A fifth simultaneous large upload gets the decided 503
3. **1 scenarios**: `</html>`
   - failed step: Then the response status is 414 (1)
   - in 1 features, for example: An excessively long URL gets 414 problem json
4. **1 scenarios**: `Assertion Failed: {'Server': 'nginx', 'Date': 'Mon, <n> Dec <n> <n>:<n>:<n> GMT', 'Content-Type': 'application/json', 'Transfer-Encoding': 'chunked', 'Connection': 'keep-alive', 'X-Correlation-Id': '<hex>'}`
   - failed step: And the response header "Vary" contains "Accept" (1)
   - in 1 features, for example: Negotiated responses carry Content-Type and Vary Accept
5. **1 scenarios**: `Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'title': 'Invalid input', 'detail': 'Property declared as both object and datatype property', 'in': 'body', 'name': 'vocabularyFile', 'location': "resource 'http://example.org/6a809450f080/p'"}]`
   - failed step: And the issue named "vocabularyFile" has location "resource '<http://example.org/{run}/p>'" (1)
   - in 1 features, for example: S3 reports each dual-use property once at its resource
6. **1 scenarios**: `Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'title': 'Invalid input', 'detail': 'Duplicate preferred label for the same language', 'in': 'body', 'name': 'vocabularyFile', 'location': "resource 'http://example.org/56aa00c661ff/s', language 'en'"}]`
   - failed step: And the issue named "vocabularyFile" has location "resource '<http://example.org/{run}/s>', language 'en'" (1)
   - in 1 features, for example: S4 compares language tags case-insensitively and writes the lower-case tag
7. **1 scenarios**: `Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'title': 'Invalid input', 'detail': 'Duplicate preferred label for the same language', 'in': 'body', 'name': 'vocabularyFile', 'location': "resource 'http://example.org/4c3896794d0e/s', language 'none'"}]`
   - failed step: And the issue named "vocabularyFile" has location "resource '<http://example.org/{run}/s>', language 'none'" (1)
   - in 1 features, for example: S4 treats two untagged preferred labels as duplicates
8. **1 scenarios**: `Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'title': 'Invalid input', 'detail': 'Resource is an instance of disjoint classes', 'in': 'body', 'name': 'vocabularyFile', 'location': "resource 'http://example.org/3a0ed64f5f86/s'"}]`
   - failed step: And the issue named "vocabularyFile" has location "resource '<http://example.org/{run}/s>'" (1)
   - in 1 features, for example: S5 returns one issue per resource for multiple disjoint pairs
9. **1 scenarios**: `Assertion Failed: {'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'title': 'Invalid input', 'detail': 'Duplicate preferred label for the same language', 'in': 'body', 'name': 'vocabularyFile', 'location': "resource 'http://example.org/5ce57bb63ce0/<n>/s0', language 'en'"}`
   - failed step: And the issue at index 0 has location containing "/s0>" (1)
   - in 1 features, for example: More than 1000 validation issues are truncated in file order
10. **1 scenarios**: `- button "Cancel"`
   - failed step: And the UI button "Cancel" has focus (1)
   - in 1 features, for example: Confirmed status changes show the new status and notification
11. **1 scenarios**: `- button "Next page" [disabled]`
   - failed step: Then the UI alert contains all of "Vocabulary not found. The status was not changed.|Vocabulary with name 'Gone{run}' was not found." (1)
   - in 1 features, for example: A missing vocabulary status change shows one alert and changes nothing
12. **1 scenarios**: `- listitem: Duplicate preferred label for the same language (resource 'http://example.org/165949da1c9d/semantic/second', language 'en')`
   - failed step: And the UI region "Validation report" contains "resource '<http://example.org/{run}/semantic/first>', language 'en'" (1)
   - in 1 features, for example: Semantic submit reports every error and allows correction
13. **1 scenarios**: `- button "Next page"`
   - failed step: Then the UI shows text "Page 2 of 2" (1)
   - in 1 features, for example: The list uses server pages of twenty rows
