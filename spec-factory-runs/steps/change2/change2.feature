Feature: Change 2 - the part limit and versions of a deprecated vocabulary

  @D215 @D121 @negative
  Scenario: 65 parts are refused also when only parts with an empty name pass the limit
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields and 61 additional empty-name parts:
      | field       | value            |
      | name        | Vocab{run}       |
      | description | Sixty-five parts |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has 1 issues
    And the response has one issue in "body" named "body"
    And no vocabulary named Vocab{run} is listed

  @D215 @D121 @negative
  Scenario: The part limit holds for a new version
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    And the current history of "Vocab{run}" is recorded
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields and 62 additional empty-name parts:
      | field       | value            |
      | description | Sixty-five parts |
      | changelog   | Second change.   |
    Then the response status is 400
    And the response has 1 issues
    And the response has one issue in "body" named "body"
    And the history of "Vocab{run}" matches the recorded history

  @D215 @D121
  Scenario: A new version with exactly 64 parts is accepted
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields and 61 additional empty-name parts:
      | field       | value            |
      | description | Sixty-four parts |
      | changelog   | Second change.   |
    Then the response status is 201
    And the response JSON field "version" is 2

  @D216 @D4 @negative
  Scenario: No version of a deprecated vocabulary can be made ACTIVE
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" has 2 versions
    And vocabulary "Vocab{run}" is changed to vocabulary status "DEPRECATED"
    And the current history of "Vocab{run}" is recorded
    And the current vocabulary detail of "Vocab{run}" is recorded
    When I send "PATCH" to "/vocabularies/Vocab{run}/versions/2" with JSON:
      """
      {"status": "ACTIVE"}
      """
    Then the response status is 409
    And the response is a problem with type "urn:problem-type:simpl:conflict"
    And the response problem detail is "Vocabulary 'Vocab{run}' is deprecated. Set the vocabulary to ACTIVE first."
    When I send "PATCH" to "/vocabularies/Vocab{run}/versions/1" with JSON:
      """
      {"status": "ACTIVE"}
      """
    Then the response status is 409
    And the response problem detail is "Vocabulary 'Vocab{run}' is deprecated. Set the vocabulary to ACTIVE first."
    And the history of "Vocab{run}" matches the recorded history
    And the vocabulary detail of "Vocab{run}" matches the recorded detail

  @D216 @D4
  Scenario: After the vocabulary is ACTIVE again an older version can be made ACTIVE
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" has 2 versions
    And vocabulary "Vocab{run}" is changed to vocabulary status "DEPRECATED"
    And vocabulary "Vocab{run}" is changed to vocabulary status "ACTIVE"
    When I send "PATCH" to "/vocabularies/Vocab{run}/versions/1" with JSON:
      """
      {"status": "ACTIVE"}
      """
    Then the response status is 200
    And version 1 of "Vocab{run}" has version status "ACTIVE"
    And version 2 of "Vocab{run}" has version status "ACTIVE"
    And vocabulary "Vocab{run}" has vocabulary status "ACTIVE"

  @D216 @D4 @negative
  Scenario: The same status keeps its own text in a deprecated vocabulary
    Given I am authenticated as "ga-admin"
    And a deprecated vocabulary "Vocab{run}" exists
    When I send "PATCH" to "/vocabularies/Vocab{run}/versions/1" with JSON:
      """
      {"status": "DEPRECATED"}
      """
    Then the response status is 409
    And the response problem detail is "Vocabulary version is already in status DEPRECATED"

  @D216 @D82
  Scenario: Deprecating a vocabulary and activating a version at the same time never leaves an ACTIVE version
    Given I am authenticated as "ga-admin"
    Then 10 times, deprecating "Race{run}" while its version 1 is made ACTIVE leaves every version DEPRECATED
