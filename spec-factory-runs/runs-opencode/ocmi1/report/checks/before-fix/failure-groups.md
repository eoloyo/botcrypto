## Failure groups (18 failed scenarios, 16 distinct causes)

Grouped by the normalised message of the first failed step (pipeline/failure_groups.py). Scenarios in one group most likely share one cause: look for that cause first, in the build or the stack, before fixing scenarios one by one.

1. **3 scenarios**: `ASSERT FAILED: No issue with detail 'Literal value for object property' and location 'statement \'<https://example.org/s1#subject> <https://example.org/s1#prop> \\"literal\\"\'' in [{'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'href': 'https://www.belgif.be/specification/rest/ap`
   - failed step: And the validation report has an issue with detail "Literal value for object property" and location "statement '<https://example.org/s1#subject> <https://example.org/s1#prop> \"literal\"'" (3)
   - in 3 features, for example: S1 reports a literal for an object property with an N-Triples location; Invalid new version data is rejected and leaves the existing version unchanged
2. **1 scenarios**: `ASSERT FAILED: Expected status 401, got 200: {"page":<n>,"totalPages":118,"total":<n>,"pageSize":<n>,"self":"/vocabularies?page=<n>&pageSize=<n>","first":"/vocabularies?page=<n>&pageSize=<n>","next":"/vocabularies?page=<n>&pageSize=<n>","last":"/vocabularies?page=118&pageSize=<n>","items":[{"href":"/vocabularie`
   - failed step: Then the response is a problem with status 401 and type "urn:problem-type:simpl:unauthorized" (1)
   - in 1 features, for example: An expired token is rejected
3. **1 scenarios**: `ASSERT FAILED: Statuses were [201, 201, 201, 201, 201]: ['{"href":"/vocabularies/R5D6EE92ESlot20/versions/<n>","contentHref":"https://authority.example/vocabulary-manager/content/R5D6EE92ESlot20/versions/<n>","latestVersionHref":"/vocabularies/R5D6EE92ESlot20/ve', '{"href":"/vocabularies/R5D6EE92ESlot21`
   - failed step: Then four uploads succeeded and the fifth got the upload slot 503 (1)
   - in 1 features, for example: A fifth concurrent upload gets the upload slot 503 with Retry-After
4. **1 scenarios**: `ASSERT FAILED: total was <n>`
   - failed step: And the response has paging page 1, pageSize 20, total 0, totalPages 0 (1)
   - in 1 features, for example: Date filters accept a day and a UTC date-time and reject invalid values
5. **1 scenarios**: `(no message)`
   - failed step: And the vocabulary "QueryWrite" matches the remembered state "queryWriteBefore" (1)
   - in 1 features, for example: Query parameters are rejected on POST, PATCH and DELETE operations
6. **1 scenarios**: `ASSERT FAILED: Field items.1.contentHref was 'https://authority.example/vocabulary-manager/content/RFFCAD002SearchTarget', expected 'https://authority.example/vocabulary-manager/content/RFFCAD002SearchTarget/versions/<n>'`
   - failed step: And the response JSON field "items.1.contentHref" equals "{contentBase}/content/@mapped:SearchTarget/versions/1" (1)
   - in 1 features, for example: Internal search returns latest and version references in request order without paging links
7. **1 scenarios**: `ASSERT FAILED: Detail was "Vocabulary with name 'RBE83C760UnknownStatusName' was not found.", expected "Vocabulary with name 'UnknownStatusName' was not found."`
   - failed step: And the problem detail is "Vocabulary with name 'UnknownStatusName' was not found." (1)
   - in 1 features, for example: Changing the status of an unknown vocabulary returns 404
8. **1 scenarios**: `ASSERT FAILED: Detail was "Vocabulary with name 'RE11B3BFBUnknownStatusName' was not found.", expected "Vocabulary with name 'UnknownStatusName' was not found."`
   - failed step: And the problem detail is "Vocabulary with name 'UnknownStatusName' was not found." (1)
   - in 1 features, for example: Invalid version status requests return the decided errors
9. **1 scenarios**: `ASSERT FAILED: No issue with detail 'Literal value for object property' and location 'statement \'<https://example.org/s1lang#subject> <https://example.org/s1lang#prop> \\"hello\\"@en\'' in [{'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'href': 'https://www.belgif.be/specificatio`
   - failed step: And the validation report has an issue with detail "Literal value for object property" and location "statement '<https://example.org/s1lang#subject> <https://example.org/s1lang#prop> \"hello\"@en'" (1)
   - in 1 features, for example: S1 location writes a language tagged literal in N-Triples form
10. **1 scenarios**: `ASSERT FAILED: No issue with detail 'Literal value for object property' and location 'statement \'<https://example.org/multi#subj> <https://example.org/multi#prop> \\"bad literal\\"\'' in [{'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'href': 'https://www.belgif.be/specification/`
   - failed step: And the validation report has an issue with detail "Literal value for object property" and location "statement '<https://example.org/multi#subj> <https://example.org/multi#prop> \"bad literal\"'" (1)
   - in 1 features, for example: All semantic errors are returned in a single response
11. **1 scenarios**: `ASSERT FAILED: Field issues.0.location was "resource '<https://example.org/many#s0315>', language 'en'", expected to contain 's0000'`
   - failed step: And the response JSON field "issues.0.location" contains "s0000" (1)
   - in 1 features, for example: A validation report with more than 1000 issues is truncated to 1000
12. **1 scenarios**: `ASSERT FAILED: No issue with detail 'Literal value for object property' and location 'statement \'_:b1 <https://example.org/bnode#prop> \\"literal\\"\'' in [{'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/invalidInp`
   - failed step: And the validation report has an issue with detail "Literal value for object property" and location "statement '_:b1 <https://example.org/bnode#prop> \"literal\"'" (1)
   - in 1 features, for example: Blank nodes in S1 locations use the decided forms
13. **1 scenarios**: `ASSERT FAILED: No warning deprecatedVocabularyReference with "Referenced internal vocabulary 'RBC2D950DRefHighestCreate' version <n> is deprecated. Use version <n>, the latest ACTIVE version." in [{'code': 'deprecatedVocabularyReference', 'description': "Referenced internal vocabulary 'RBC2D950DRefHighe`
   - failed step: And the response has a validation warning with code "deprecatedVocabularyReference" and description "Referenced internal vocabulary '{name:RefHighestCreate}' version 2 is deprecated. Use version 1, the latest ACTIVE version." (1)
   - in 1 features, for example: Create resolves aliases, ignores the vocabulary itself and uses the highest version for name-only references
14. **1 scenarios**: `ASSERT FAILED: No warning deprecatedVocabularyReference with "Referenced internal vocabulary 'R77992DA1RefHighestVersion' version <n> is deprecated. Use version <n>, the latest ACTIVE version." in [{'code': 'deprecatedVocabularyReference', 'description': "Referenced internal vocabulary 'R77992DA1RefHigh`
   - failed step: And the response has a validation warning with code "deprecatedVocabularyReference" and description "Referenced internal vocabulary '{name:RefHighestVersion}' version 2 is deprecated. Use version 1, the latest ACTIVE version." (1)
   - in 1 features, for example: New version resolves aliases, ignores the vocabulary itself and uses the highest version for name-only references
15. **1 scenarios**: `ASSERT FAILED: validationWarnings was []`
   - failed step: And the response has 1 validation warnings (1)
   - in 1 features, for example: An external reference gives a validation warning on creation and is not stored

1 smaller groups (1 scenarios) are in the list below.
