Feature: Create and change vocabulary versions

  @AC_SIMPL-18173_AC1 @AC_SIMPL-18187_AC2 @AC_SIMPL-18190_AC1 @D4 @D5 @D6 @D7 @D25 @D26 @D27 @D28 @D33 @API-12
  Scenario: A valid new version gets the next number and deprecates every older ACTIVE version
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/v2/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ;
        skos:prefLabel "Version two"@en .
      """
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value              |
      | description | Second description |
      | changelog   | Added terms.    |
    Then the response status is 201
    And the response content type is "application/json"
    And the response header "Location" is "/vocabularies/Vocab{run}/versions/2"
    And the response JSON field "href" is "/vocabularies/Vocab{run}/versions/2"
    And the response JSON field "latestVersionHref" is "/vocabularies/Vocab{run}/versions/2"
    And the response JSON field "version" is 2
    And the response JSON field "status" is "ACTIVE"
    And the response JSON field "description" is "Second description"
    And the response JSON field "changelog" is "Added terms."
    And the response JSON field "createdBy" is "ga-admin@example.com"
    And the response JSON field "validationWarnings" contains an empty array
    And version 1 of "Vocab{run}" has version status "DEPRECATED"
    And version 2 of "Vocab{run}" has version status "ACTIVE"
    When I read vocabulary "Vocab{run}"
    Then the response JSON field "version" is 2
    And the response JSON field "description" is "Second description"
    And the response JSON field "status" is "ACTIVE"

  @D4 @D25
  Scenario: Version creation updates the vocabulary and affected version dates
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" has 3 versions
    And the current history of "Vocab{run}" is recorded
    And the current vocabulary detail of "Vocab{run}" is recorded
    And I wait 1.1 seconds
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value          |
      | description | Fourth version |
      | changelog   | Fourth change. |
    Then the response status is 201
    And the response JSON field "version" is 4
    And the version creation dates changed from the recorded values

  @D4 @D25
  Scenario: A vocabulary status PATCH updates only the vocabulary date
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" has 2 versions
    And the current history of "Vocab{run}" is recorded
    And the current vocabulary detail of "Vocab{run}" is recorded
    And I wait 1.1 seconds
    When I send "PATCH" to "/vocabularies/Vocab{run}" with JSON:
      """
      {"status": "DEPRECATED"}
      """
    Then the response status is 200
    And vocabulary "Vocab{run}" has vocabulary status "DEPRECATED"
    And the vocabulary PATCH changed only the vocabulary date

  @D3 @D4 @D160
  Scenario: Manual reactivation allows two ACTIVE versions and the next version deprecates both
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" has 2 versions
    And version 1 of vocabulary "Vocab{run}" has version status "ACTIVE"
    When I read the history of "Vocab{run}"
    Then the response JSON field "items.0.status" is "ACTIVE"
    And the response JSON field "items.1.status" is "ACTIVE"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value       |
      | description | Third version |
      | changelog   | Third change. |
    Then the response status is 201
    And the response JSON field "version" is 3
    And version 1 of "Vocab{run}" has version status "DEPRECATED"
    And version 2 of "Vocab{run}" has version status "DEPRECATED"
    And version 3 of "Vocab{run}" has version status "ACTIVE"

  @D3 @D208
  Scenario: A new version of a DEPRECATED vocabulary leaves the vocabulary status unchanged
    Given I am authenticated as "ga-admin"
    And a deprecated vocabulary "Vocab{run}" exists
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value       |
      | description | New version |
      | changelog   | New change. |
    Then the response status is 201
    And the response JSON field "version" is 2
    And vocabulary "Vocab{run}" has vocabulary status "DEPRECATED"
    And version 2 of "Vocab{run}" has version status "ACTIVE"

  @D4 @D48 @negative @BLG-err-problem
  Scenario: A vocabulary PATCH requesting its current status gets 409
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    When I send "PATCH" to "/vocabularies/Vocab{run}" with JSON:
      """
      {"status": "ACTIVE"}
      """
    Then the response status is 409
    And the response is a problem with type "urn:problem-type:simpl:conflict"
    And the response problem detail is "Vocabulary is already in status ACTIVE"
    And vocabulary "Vocab{run}" has vocabulary status "ACTIVE"

  @D4 @D48 @negative @BLG-err-problem
  Scenario: A version PATCH requesting its current status gets 409
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" has 2 versions
    When I send "PATCH" to "/vocabularies/Vocab{run}/versions/1" with JSON:
      """
      {"status": "DEPRECATED"}
      """
    Then the response status is 409
    And the response is a problem with type "urn:problem-type:simpl:conflict"
    And the response problem detail is "Vocabulary version is already in status DEPRECATED"

  @D4 @D160
  Scenario: A manual version status change updates only that version and the last update dates
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" has 2 versions
    And the current history of "Vocab{run}" is recorded
    And the current vocabulary detail of "Vocab{run}" is recorded
    And I wait 1.1 seconds
    When I send "PATCH" to "/vocabularies/Vocab{run}/versions/1" with JSON:
      """
      {"status": "ACTIVE"}
      """
    Then the response status is 200
    And the response JSON field "status" is "ACTIVE"
    And version 2 of "Vocab{run}" has version status "ACTIVE"
    And vocabulary "Vocab{run}" has vocabulary status "ACTIVE"
    And the last update dates of "Vocab{run}" changed from the recorded values

  @AC_SIMPL-18173_AC2 @D8 @D37 @negative @BLG-err-problem
  Scenario: Invalid new version data leaves every existing version unchanged
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    And the current history of "Vocab{run}" is recorded
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value       |
      | description | Missing changelog |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "changelog"
    And the history of "Vocab{run}" matches the recorded history

  @AC_SIMPL-18173_AC3 @D24 @D49 @D66 @negative @BLG-err-problem
  Scenario: A new version for a valid unknown name gets the decided 404
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies/Missing{run}/versions" with form fields:
      | field       | value       |
      | description | Description |
      | changelog   | Change.     |
    Then the response status is 404
    And the response is a problem with type "urn:problem-type:belgif:resourceNotFound"
    And the response problem detail is "Vocabulary with name 'Missing{run}' was not found."
    And the response has one issue in "path" named "vocabularyName"

  @D49 @D51 @negative @BLG-err-problem
  Scenario: A malformed path name is rejected before the not-found check
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies/lower/versions" with form fields:
      | field       | value       |
      | description | Description |
      | changelog   | Change.     |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "path" named "vocabularyName"
    And the issue named "vocabularyName" has type "urn:problem-type:belgif:input-validation:schemaViolation" and is in "path"

  @AC_SIMPL-18173_AC4 @D16 @D17 @D46 @negative @BLG-err-problem
  Scenario: A viewer cannot create a version
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Vocab{run}" exists
    And the current history of "Vocab{run}" is recorded
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value       |
      | description | Description |
      | changelog   | Change.     |
    Then the response status is 403
    And the response is a problem with type "urn:problem-type:simpl:forbidden"
    And the response problem title is "Forbidden"
    And the history of "Vocab{run}" matches the recorded history

  @AC_SIMPL-18173_AC5 @D17 @negative @BLG-err-problem
  Scenario: An unauthenticated new version request gets 401 before body validation
    Given I am not authenticated
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with raw body "not multipart" and content type text/plain
    Then the response status is 401
    And the response is a problem with type "urn:problem-type:simpl:unauthorized"
    And the response problem title is "Unauthorized"

  @AC_SIMPL-18173_AC6 @D15 @negative @BLG-err-problem @API-38
  Scenario: A new version with an unsupported media type gets 415
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with raw body "{}" and content type application/json
    Then the response status is 415
    And the response is a problem with type "urn:problem-type:simpl:unsupportedMediaType"

  @AC_SIMPL-18190_AC2 @D7 @D8 @D51 @negative @BLG-err-problem
  Scenario: A manual version form field is rejected and creates nothing
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    And the current history of "Vocab{run}" is recorded
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value       |
      | version     | 7           |
      | description | Description |
      | changelog   | Change.     |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "version"
    And the history of "Vocab{run}" matches the recorded history

  @D8 @D46 @D51 @negative @BLG-err-problem
  Scenario: Resubmitting identical content and description gets 409 and deprecates nothing
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    And a vocabulary "Vocab{run}" exists from the request file with description "Same description"
    And the current history of "Vocab{run}" is recorded
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value             |
      | description |   Same description   |
      | changelog   | A different changelog |
    Then the response status is 409
    And the response is a problem with type "urn:problem-type:simpl:conflict"
    And the response problem detail is "Version 1 of vocabulary 'Vocab{run}' already has this content and description."
    And the history of "Vocab{run}" matches the recorded history

  @D33 @D46
  Scenario: A description-only change still creates a new version
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    And a vocabulary "Vocab{run}" exists from the request file with description "Old description"
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value             |
      | description | New description   |
      | changelog   | Description only. |
    Then the response status is 201
    And the response JSON field "version" is 2
    When I download the latest content of "Vocab{run}"
    Then the response status is 200
    And the downloaded content equals the request file

  @D43 @D82 @D119
  Scenario: Four overlapping version creations all succeed with distinct sequential numbers
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    When I send 4 parallel new versions to "Vocab{run}"
    Then all parallel responses have status 201
    And the parallel version numbers are "2,3,4,5"
    And the stored version numbers of "Vocab{run}" are "1,2,3,4,5"
    And version 1 of "Vocab{run}" has version status "DEPRECATED"
    And version 2 of "Vocab{run}" has version status "DEPRECATED"
    And version 3 of "Vocab{run}" has version status "DEPRECATED"
    And version 4 of "Vocab{run}" has version status "DEPRECATED"
    And version 5 of "Vocab{run}" has version status "ACTIVE"

  @AC_SIMPL-18175_AC2 @D24 @D49 @D66 @negative @BLG-err-problem
  Scenario: A status change for an unknown vocabulary gets the decided 404
    Given I am authenticated as "ga-admin"
    When I send "PATCH" to "/vocabularies/Missing{run}" with JSON:
      """
      {"status": "DEPRECATED"}
      """
    Then the response status is 404
    And the response is a problem with type "urn:problem-type:belgif:resourceNotFound"
    And the response problem detail is "Vocabulary with name 'Missing{run}' was not found."
    And the response has one issue in "path" named "vocabularyName"

  @AC_SIMPL-18175_AC3 @D4 @D8 @negative @BLG-err-problem
  Scenario: An unsupported vocabulary status is rejected and leaves the status unchanged
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    When I send "PATCH" to "/vocabularies/Vocab{run}" with JSON:
      """
      {"status": "UNKNOWN"}
      """
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "status"
    And vocabulary "Vocab{run}" has vocabulary status "ACTIVE"
    When I send "PATCH" to "/vocabularies/Vocab{run}/versions/1" with JSON:
      """
      {"status": "UNKNOWN"}
      """
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "status"
    And version 1 of "Vocab{run}" has version status "ACTIVE"

  @D43 @D82
  Scenario: Two identical overlapping status changes return 200 and then 409
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    When I send 2 parallel status PATCH requests to "Vocab{run}" with status "DEPRECATED"
    Then the parallel status responses have one 200 and one 409
    And vocabulary "Vocab{run}" has vocabulary status "DEPRECATED"

  @D43 @D82
  Scenario: Two overlapping creates for one name produce one vocabulary
    Given I am authenticated as "ga-admin"
    When I send 2 parallel create requests for "Vocab{run}"
    Then the parallel responses have one 201 and one 409
    When I send "GET" to "/vocabularies?name={run}"
    Then the response status is 200
    And the response JSON field "total" is 1
    And the response JSON field "items" has 1 entries
