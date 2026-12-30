Feature: Change 1 - the four choices, through the API

  @D211
  Scenario: A create without a change log stores the text Initial version.
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value         |
      | name        | Vocab{run}    |
      | description | No change log |
    Then the response status is 201
    And the response JSON field "version" is 1
    And the response JSON field "changelog" is "Initial version."
    When I read version 1 of "Vocab{run}"
    Then the response status is 200
    And the response JSON field "changelog" is "Initial version."

  @D211 @D37 @negative
  Scenario: A blank change log on a create is still refused
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send a create for "Vocab{run}" with a blank change log
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "changelog"
    And no vocabulary named Vocab{run} is listed

  @D211 @negative
  Scenario: A new version without a change log is refused and changes nothing
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    And the current history of "Vocab{run}" is recorded
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value         |
      | description | No change log |
    Then the response status is 400
    And the response has one issue in "body" named "changelog"
    And the history of "Vocab{run}" matches the recorded history

  @AC_SIMPL-18184_AC2 @D212 @D9 @D47 @negative
  Scenario: Deprecated and missing references are reported together
    Given I am authenticated as "ga-admin"
    And a vocabulary "Older{run}" has 2 versions
    And a deprecated vocabulary "Gone{run}" exists
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix older: <{contentBase}/content/Older{run}/versions/1#> .
      @prefix gone: <{contentBase}/content/Gone{run}#> .
      @prefix missing: <{contentBase}/content/Missing{run}#> .
      ex:s ex:related older:Thing, gone:Thing, missing:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Consumer{run}    |
      | description | Three wrong references |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response has 3 issues
    And the response issue details contain "Referenced internal vocabulary 'Older{run}' version 1 is deprecated. Use version 2, the latest ACTIVE version."
    And the response issue details contain "Referenced internal vocabulary 'Gone{run}' version 1 is deprecated. The vocabulary 'Gone{run}' is deprecated."
    And the response issue details contain "Referenced internal vocabulary 'Missing{run}' does not exist."
    And no vocabulary named Consumer{run} is listed

  @D212 @D12 @D47 @negative
  Scenario: A reference without a version is refused when the latest version is deprecated
    Given I am authenticated as "ga-admin"
    And a vocabulary "Target{run}" has 2 versions
    And version 1 of vocabulary "Target{run}" has version status "ACTIVE"
    And version 2 of vocabulary "Target{run}" has version status "DEPRECATED"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix target: <{contentBase}/content/Target{run}#> .
      ex:s ex:related target:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Consumer{run}    |
      | description | Latest is deprecated |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response has 1 issues
    And the issue named "vocabularyFile" has detail "Referenced internal vocabulary 'Target{run}' version 2 is deprecated. Use version 1, the latest ACTIVE version."
    And no vocabulary named Consumer{run} is listed

  @D212 @D4
  Scenario: A reference to a version that was set back to ACTIVE is accepted
    Given I am authenticated as "ga-admin"
    And a vocabulary "Target{run}" has 2 versions
    And version 1 of vocabulary "Target{run}" has version status "ACTIVE"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix target: <{contentBase}/content/Target{run}/versions/1#> .
      ex:s ex:related target:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Consumer{run}    |
      | description | Reactivated reference |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response has no validation warnings

  @D212 @D3 @D47 @negative
  Scenario: A version set back to ACTIVE in a deprecated vocabulary is still refused as a reference
    Given I am authenticated as "ga-admin"
    And a deprecated vocabulary "Target{run}" exists
    And version 1 of vocabulary "Target{run}" has version status "ACTIVE"
    And vocabulary "Target{run}" has vocabulary status "DEPRECATED"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix target: <{contentBase}/content/Target{run}/versions/1#> .
      ex:s ex:related target:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Consumer{run}    |
      | description | Effectively deprecated |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response has 1 issues
    And the issue named "vocabularyFile" has detail "Referenced internal vocabulary 'Target{run}' version 1 is deprecated. The vocabulary 'Target{run}' is deprecated."
    And no vocabulary named Consumer{run} is listed

  @D213 @D4
  Scenario: A new version of a deprecated vocabulary with two versions leaves only the new one ACTIVE
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" has 2 versions
    And vocabulary "Vocab{run}" is changed to vocabulary status "DEPRECATED"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value         |
      | description | Third version |
      | changelog   | Third change. |
    Then the response status is 201
    And the response JSON field "version" is 3
    And vocabulary "Vocab{run}" has vocabulary status "ACTIVE"
    And version 1 of "Vocab{run}" has version status "DEPRECATED"
    And version 2 of "Vocab{run}" has version status "DEPRECATED"
    And version 3 of "Vocab{run}" has version status "ACTIVE"

  @D213 @D8 @negative
  Scenario: A refused new version leaves a deprecated vocabulary DEPRECATED
    Given I am authenticated as "ga-admin"
    And a deprecated vocabulary "Vocab{run}" exists
    And the current history of "Vocab{run}" is recorded
    And the current vocabulary detail of "Vocab{run}" is recorded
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
    And vocabulary "Vocab{run}" has vocabulary status "DEPRECATED"
    And the history of "Vocab{run}" matches the recorded history
    And the vocabulary detail of "Vocab{run}" matches the recorded detail

  @AC_SIMPL-18175_AC1 @D214
  Scenario: Deprecating a vocabulary deprecates all its versions and activating it activates only the latest
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" has 3 versions
    And version 1 of vocabulary "Vocab{run}" has version status "ACTIVE"
    When I send "PATCH" to "/vocabularies/Vocab{run}" with JSON:
      """
      {"status": "DEPRECATED"}
      """
    Then the response status is 200
    And version 1 of "Vocab{run}" has version status "DEPRECATED"
    And version 2 of "Vocab{run}" has version status "DEPRECATED"
    And version 3 of "Vocab{run}" has version status "DEPRECATED"
    When I send "PATCH" to "/vocabularies/Vocab{run}" with JSON:
      """
      {"status": "ACTIVE"}
      """
    Then the response status is 200
    And version 1 of "Vocab{run}" has version status "DEPRECATED"
    And version 2 of "Vocab{run}" has version status "DEPRECATED"
    And version 3 of "Vocab{run}" has version status "ACTIVE"

  @D214 @D4
  Scenario: Activating a vocabulary deprecates an older version that was set back by hand
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" has 2 versions
    And vocabulary "Vocab{run}" is changed to vocabulary status "DEPRECATED"
    And version 1 of vocabulary "Vocab{run}" has version status "ACTIVE"
    And vocabulary "Vocab{run}" has vocabulary status "DEPRECATED"
    When I send "PATCH" to "/vocabularies/Vocab{run}" with JSON:
      """
      {"status": "ACTIVE"}
      """
    Then the response status is 200
    And version 1 of "Vocab{run}" has version status "DEPRECATED"
    And version 2 of "Vocab{run}" has version status "ACTIVE"

  @D214 @D4 @negative
  Scenario: Deprecating a vocabulary twice gets 409 and changes no version
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" has 2 versions
    And vocabulary "Vocab{run}" is changed to vocabulary status "DEPRECATED"
    And version 1 of vocabulary "Vocab{run}" has version status "ACTIVE"
    And the current history of "Vocab{run}" is recorded
    When I send "PATCH" to "/vocabularies/Vocab{run}" with JSON:
      """
      {"status": "DEPRECATED"}
      """
    Then the response status is 409
    And the response problem detail is "Vocabulary is already in status DEPRECATED"
    And the history of "Vocab{run}" matches the recorded history
