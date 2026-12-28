Feature: Validate vocabulary content and references during creation

  @AC_SIMPL-18181_AC1 @AC_SIMPL-18183_AC1 @AC_SIMPL-18194_AC2 @D9 @D10 @D14
  Scenario: Valid syntax and semantics pass both validation steps during creation
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Vocab{run}       |
      | description | Valid content    |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response JSON field "status" is "ACTIVE"
    And the response JSON field "validationWarnings" contains an empty array
    And the response JSON field "issues" has no value

  @AC_SIMPL-18181_AC2 @AC_SIMPL-18194_AC1 @D8 @D9 @D10 @D65 @negative @BLG-err-problem
  Scenario: Invalid Turtle returns one located syntax error and stores nothing
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/invalid.ttl"
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Vocab{run}       |
      | description | Invalid content  |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has 1 issues
    And the response has one issue in "body" named "vocabularyFile"
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has detail containing "Encountered invalid Turtle syntax"
    And the issue named "vocabularyFile" has location containing "line "
    And no vocabulary named Vocab{run} is listed

  @AC_SIMPL-18181_AC2 @D8 @D9 @negative @BLG-err-problem
  Scenario: Syntax failure stops validation and leaves previous versions unchanged
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    And the current history of "Vocab{run}" is recorded
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "also semantically invalid" .
      this is not Turtle
      """
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value       |
      | description | Invalid     |
      | changelog   | Invalid.    |
    Then the response status is 400
    And the response has 1 issues
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has detail containing "Encountered invalid Turtle syntax"
    And the history of "Vocab{run}" matches the recorded history

  @D9 @D70 @negative @BLG-err-problem
  Scenario: A zero-byte file passes field shape but fails S6
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Vocab{run}       |
      | description | Empty content    |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response has 1 issues
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has detail "Vocabulary contains no statements"
    And the issue named "vocabularyFile" has location "document"
    And no vocabulary named Vocab{run} is listed

  @D9 @D65 @D140 @D181 @negative @BLG-err-problem
  Scenario: S1 reports a literal object of an object property in N-Triples form
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "literal" .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | S1          |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response has 1 issues
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has detail "Literal value for object property"
    And the issue named "vocabularyFile" has location "statement '<http://example.org/{run}/s> <http://example.org/{run}/p> \"literal\"'"
    And no vocabulary named Vocab{run} is listed

  @D9 @D65 @D181 @negative @BLG-err-problem
  Scenario: S2 reports an IRI object of a datatype property
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:DatatypeProperty .
      ex:s ex:p ex:o .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | S2          |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response has 1 issues
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has detail "Resource value for datatype property"
    And the issue named "vocabularyFile" has location "statement '<http://example.org/{run}/s> <http://example.org/{run}/p> <http://example.org/{run}/o>'"

  @D9 @D65 @D199 @negative @BLG-err-problem
  Scenario: S2 writes an anonymous blank node as empty brackets
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:DatatypeProperty .
      ex:s ex:p [ ] .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | S2 blank node |
      | changelog   | Initial version. |
    Then the response status is 400
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has location "statement '<http://example.org/{run}/s> <http://example.org/{run}/p> []'"

  @D9 @D65 @D199 @negative @BLG-err-problem
  Scenario: S2 writes a named blank node with its label
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:DatatypeProperty .
      ex:s ex:p _:b0 .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Vocab{run}       |
      | description | S2 named blank  |
      | changelog   | Initial version. |
    Then the response status is 400
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has location containing "_:b0"

  @D9 @D65 @D144 @negative @BLG-err-problem
  Scenario: S3 reports each dual-use property once at its resource
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:DatatypeProperty, owl:ObjectProperty .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | S3          |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response has 1 issues
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has detail "Property declared as both object and datatype property"
    And the issue named "vocabularyFile" has location "resource '<http://example.org/{run}/p>'"

  @D9 @D53 @D65 @D142 @negative @BLG-err-problem
  Scenario: S4 compares language tags case-insensitively and writes the lower-case tag
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:s skos:prefLabel "first"@EN, "second"@en .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | S4          |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response has 1 issues
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has detail "Duplicate preferred label for the same language"
    And the issue named "vocabularyFile" has location "resource '<http://example.org/{run}/s>', language 'en'"

  @D9 @D53 @D65 @negative @BLG-err-problem
  Scenario: S4 treats two untagged preferred labels as duplicates
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:s skos:prefLabel "first", "second" .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | S4 untagged |
      | changelog   | Initial version. |
    Then the response status is 400
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has location "resource '<http://example.org/{run}/s>', language 'none'"

  @D9 @D53
  Scenario: One untagged and one tagged preferred label do not violate S4
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:s skos:prefLabel "first", "second"@en .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | Valid S4    |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response has no validation warnings

  @D9 @D65 @D143 @negative @BLG-err-problem
  Scenario: S5 returns one issue per resource for multiple disjoint pairs
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:A a owl:Class ; owl:disjointWith ex:B, ex:C .
      ex:B a owl:Class .
      ex:C a owl:Class .
      ex:s a ex:A, ex:B, ex:C .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | S5          |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response has 1 issues
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has detail "Resource is an instance of disjoint classes"
    And the issue named "vocabularyFile" has location "resource '<http://example.org/{run}/s>'"

  @AC_SIMPL-18183_AC2 @AC_SIMPL-18194_AC1 @D8 @D9 @D53 @negative @BLG-err-problem
  Scenario: Semantic validation returns all errors and stores nothing
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:p a owl:ObjectProperty, owl:DatatypeProperty .
      ex:s1 skos:prefLabel "first"@en, "second"@en .
      ex:s2 skos:prefLabel "first", "second" .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | Many errors |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has 3 issues
    And the response issue details contain "Property declared as both object and datatype property|Duplicate preferred label for the same language"
    And no vocabulary named Vocab{run} is listed

  @D8 @D12 @D47 @D65 @negative @BLG-err-problem
  Scenario: S7 identifies a missing internal version and its prefix location
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix missing: <{contentBase}/content/Missing{run}/versions/9#> .
      ex:s ex:related missing:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | Missing reference |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response has 1 issues
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has detail "Referenced internal vocabulary 'Missing{run}' version 9 does not exist."
    And the issue named "vocabularyFile" has location "prefix 'missing' -> '{contentBase}/content/Missing{run}/versions/9#'"
    And no vocabulary named Vocab{run} is listed

  @D12 @D47 @negative @BLG-err-problem
  Scenario: S7 identifies a missing internal vocabulary without a version
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix missing: <{contentBase}/content/Missing{run}#> .
      ex:s ex:related missing:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | Missing name |
      | changelog   | Initial version. |
    Then the response status is 400
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has detail "Referenced internal vocabulary 'Missing{run}' does not exist."

  @D12 @D69 @D192 @negative @BLG-err-problem
  Scenario Outline: A non-numeric or empty internal version is an S7 error
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix missing: <<namespace>> .
      ex:s ex:related missing:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | Bad version |
      | changelog   | Initial version. |
    Then the response status is 400
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has detail "Referenced internal vocabulary 'Missing{run}' version <version> does not exist."
    And the issue named "vocabularyFile" has location "prefix 'missing' -> '<namespace>'"

    Examples:
      | namespace                                               | version |
      | {contentBase}/content/Missing{run}/versions/abc         | abc     |
      | {contentBase}/content/Missing{run}/versions/            |         |

  @D12 @D69
  Scenario Outline: An internal-looking namespace without a valid name is external
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix other: <<namespace>> .
      ex:s ex:related other:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | External shape |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response has validation warning with code "externalReferenceSkipped"
    And the warning with code "externalReferenceSkipped" has location "prefix 'other' -> '<namespace>'"

    Examples:
      | namespace                          |
      | {contentBase}/content/             |
      | {contentBase}/content/lower        |

  @D12 @D146
  Scenario: Any further path under an existing internal name resolves to its latest version
    Given I am authenticated as "ga-admin"
    And a vocabulary "Target{run}" exists
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix target: <{contentBase}/content/Target{run}/anything/else> .
      ex:s ex:related target:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | Other path  |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response has no validation warnings

  @D12 @D145 @negative @BLG-err-problem
  Scenario: A distinct namespace declared under two prefixes is checked once
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix first: <{contentBase}/content/Missing{run}/versions/1#> .
      @prefix second: <{contentBase}/content/Missing{run}/versions/1#> .
      ex:s ex:related first:Thing, second:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | Repeated namespace |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response has 1 issues
    And the issue named "vocabularyFile" has location "prefix 'first' -> '{contentBase}/content/Missing{run}/versions/1#'"

  @D12 @D198
  Scenario: W3C namespaces are recognised by IRI rather than prefix name
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix arbitrary: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a arbitrary:ConceptScheme ;
        arbitrary:prefLabel "W3C namespace"@en .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | W3C IRI     |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response has no validation warnings

  @D10 @D12 @D65
  Scenario: An unregistered external namespace gives a non-blocking warning that is not stored
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix outside: <https://example.org/external/{run}/> .
      ex:s ex:related outside:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | External warning |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response JSON field "validationWarnings" has 1 entries
    And the response has validation warning with code "externalReferenceSkipped"
    And the warning with code "externalReferenceSkipped" has location "prefix 'outside' -> 'https://example.org/external/{run}/'"
    When I read version 1 of "Vocab{run}"
    Then the response status is 200
    And the response JSON field "validationWarnings" has no value

  @D11 @D47 @D65
  Scenario: A deprecated internal reference warns and recommends the latest ACTIVE version
    Given I am authenticated as "ga-admin"
    And a vocabulary "Target{run}" has 2 versions
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix target: <{contentBase}/content/Target{run}/versions/1#> .
      ex:s ex:related target:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Consumer{run} |
      | description | Deprecated reference |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response JSON field "validationWarnings" has 1 entries
    And the warning with code "deprecatedVocabularyReference" has description "Referenced internal vocabulary 'Target{run}' version 1 is deprecated. Use version 2, the latest ACTIVE version."
    And the warning with code "deprecatedVocabularyReference" has location "prefix 'target' -> '{contentBase}/content/Target{run}/versions/1#'"

  @D3 @D11 @D47 @D208
  Scenario: A reference to a DEPRECATED vocabulary warns without recommending a version
    Given I am authenticated as "ga-admin"
    And a deprecated vocabulary "Target{run}" exists
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix target: <{contentBase}/content/Target{run}#> .
      ex:s ex:related target:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Consumer{run} |
      | description | Deprecated vocabulary reference |
      | changelog   | Initial version. |
    Then the response status is 201
    And the warning with code "deprecatedVocabularyReference" has description "Referenced internal vocabulary 'Target{run}' version 1 is deprecated. The vocabulary 'Target{run}' is deprecated."

  @D11 @D47
  Scenario: An ACTIVE internal reference creates without a deprecation warning
    Given I am authenticated as "ga-admin"
    And a vocabulary "Target{run}" exists
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix target: <{contentBase}/content/Target{run}#> .
      ex:s ex:related target:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Consumer{run} |
      | description | Active reference |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response has no validation warnings

  @D12 @D171
  Scenario: References to the vocabulary being created are ignored
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix self: <{contentBase}/content/Vocab{run}/versions/99#> .
      ex:s ex:related self:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | Self reference |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response has no validation warnings

  @D12 @D57 @D171
  Scenario: Relative IRIs resolve against the new version content URL
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <./> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ;
        skos:prefLabel "Relative base"@en .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | Relative IRI |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response has no validation warnings

  @D9 @D125 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario: A validation report holds the first 1000 issues
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      {semantic1000}
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | Report limit |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response has 1000 issues
    And no vocabulary named Vocab{run} is listed

  @D9 @D125 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario: More than 1000 validation issues are truncated in file order
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      {semantic1001}
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | Report truncation |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response has 1000 issues
    And the response JSON field "truncated" is true
    And the issue at index 0 has location containing "/s0>"
    And the issue at index 999 has location containing "/s999>"
    And no issue location contains "/s1000>"
    And no vocabulary named Vocab{run} is listed

  @D8 @D9 @D10 @negative @BLG-err-problem
  Scenario: Semantic validation blocks a new version and leaves history unchanged
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    And the current history of "Vocab{run}" is recorded
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "literal" .
      """
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value            |
      | description | Semantic failure |
      | changelog   | Invalid.         |
    Then the response status is 400
    And the response has 1 issues
    And the issue named "vocabularyFile" has type "urn:problem-type:belgif:input-validation:invalidInput" and is in "body"
    And the issue named "vocabularyFile" has detail "Literal value for object property"
    And the history of "Vocab{run}" matches the recorded history

  @D10 @D11 @D12 @D47 @D65
  Scenario: Deprecated reference warnings apply to a new version
    Given I am authenticated as "ga-admin"
    And a vocabulary "Target{run}" has 2 versions
    And a vocabulary "Consumer{run}" exists
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix target: <{contentBase}/content/Target{run}/versions/1#> .
      ex:s ex:related target:Thing .
      """
    When I send "POST" to "/vocabularies/Consumer{run}/versions" with form fields:
      | field       | value                 |
      | description | Version with warning |
      | changelog   | Warning.             |
    Then the response status is 201
    And the response JSON field "version" is 2
    And the response JSON field "validationWarnings" has 1 entries
    And the response has validation warning with code "deprecatedVocabularyReference"
    And the warning with code "deprecatedVocabularyReference" has description "Referenced internal vocabulary 'Target{run}' version 1 is deprecated. Use version 2, the latest ACTIVE version."
    And the warning with code "deprecatedVocabularyReference" has location "prefix 'target' -> '{contentBase}/content/Target{run}/versions/1#'"
