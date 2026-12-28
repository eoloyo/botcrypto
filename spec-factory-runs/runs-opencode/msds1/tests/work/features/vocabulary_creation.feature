Feature: Create a vocabulary through the API

  @AC_SIMPL-18170_AC1 @AC_SIMPL-18187_AC1 @D5 @D6 @D7 @D10 @D25 @D26 @D27 @D28 @D31 @D39 @D58 @D110 @E1 @E2 @E4 @API-12 @API-36
  Scenario: A valid vocabulary is published as ACTIVE version 1
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ;
        skos:prefLabel "Creation test"@en .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Vocab{run}       |
      | description | Initial description |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response content type is "application/json"
    And the response header "Location" is "/vocabularies/Vocab{run}/versions/1"
    And the response JSON field "href" is "/vocabularies/Vocab{run}/versions/1"
    And the response JSON field "latestVersionHref" is "/vocabularies/Vocab{run}/versions/1"
    And the response JSON field "contentHref" is "{contentBase}/content/Vocab{run}/versions/1"
    And the response JSON field "name" is "Vocab{run}"
    And the response JSON field "version" is 1
    And the response JSON field "description" is "Initial description"
    And the response JSON field "changelog" is "Initial version."
    And the response JSON field "status" is "ACTIVE"
    And the response JSON field "createdBy" is "ga-admin@example.com"
    And the response JSON field "creationDate" has a value matching "[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z"
    And the response JSON field "lastUpdateDate" has a value matching "[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z"
    And the response JSON field "validationWarnings" contains an empty array
    When I read vocabulary "Vocab{run}"
    Then the response status is 200
    And the response JSON field "version" is 1
    And the response JSON field "status" is "ACTIVE"
    And the response JSON field "description" is "Initial description"
    And the response JSON field "createdBy" is "ga-admin@example.com"
    And the response JSON field "href" is "/vocabularies/Vocab{run}"
    And the response JSON field "contentHref" is "{contentBase}/content/Vocab{run}"
    When I read version 1 of "Vocab{run}"
    Then the response status is 200
    And the response JSON field "changelog" is "Initial version."
    And the response JSON field "latestVersionHref" is "/vocabularies/Vocab{run}/versions/1"

  @AC_SIMPL-18170_AC2 @AC_SIMPL-18175_AC1 @D3 @D24
  Scenario: A created vocabulary can be deprecated and reactivated without changing version status
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    When I send "PATCH" to "/vocabularies/Vocab{run}" with JSON:
      """
      {"status": "DEPRECATED"}
      """
    Then the response status is 200
    And the response JSON field "status" is "DEPRECATED"
    And version 1 of "Vocab{run}" has version status "ACTIVE"
    When I send "PATCH" to "/vocabularies/Vocab{run}" with JSON:
      """
      {"status": "ACTIVE"}
      """
    Then the response status is 200
    And the response JSON field "status" is "ACTIVE"
    And version 1 of "Vocab{run}" has version status "ACTIVE"

  @AC_SIMPL-18170_AC3 @D8 @D37 @D48 @D51 @negative @BLG-err-problem @API-44
  Scenario: Incomplete vocabulary data is rejected and nothing is stored
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields:
      | field     | value      |
      | name      | Vocab{run} |
      | changelog | Initial version. |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "description"
    And no vocabulary named Vocab{run} is listed

  @D8 @D15 @D37 @D51 @D54 @negative @BLG-err-problem
  Scenario: Duplicate names are compared case-insensitively before content validation
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    And the current history of "Vocab{run}" is recorded
    And the current vocabulary detail of "Vocab{run}" is recorded
    And the request file content is:
      """
      this is not Turtle
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value          |
      | name        | VOCAB{run}     |
      | description | Duplicate      |
      | changelog   | Initial version. |
    Then the response status is 409
    And the response is a problem with type "urn:problem-type:simpl:conflict"
    And the response problem detail is "Vocabulary with name 'VOCAB{run}' already exists."
    And the history of "Vocab{run}" matches the recorded history
    And the vocabulary detail of "Vocab{run}" matches the recorded detail
    When I send "GET" to "/vocabularies?name={run}"
    Then the response status is 200
    And the response JSON field "total" is 1
    And the response JSON field "items" has 1 entries

  @D8 @D52 @D79 @negative @BLG-err-problem @BLG-req-valid
  Scenario: An unknown multipart field is rejected and nothing is stored
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Vocab{run}       |
      | description | Description      |
      | changelog   | Initial version. |
      | status      | ACTIVE           |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "status"
    And no vocabulary named Vocab{run} is listed

  @D8 @D52 @D195 @negative @BLG-err-problem
  Scenario: A single-valued form field sent twice is rejected
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Vocab{run}       |
      | name        | Other{run}       |
      | description | Description      |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "name"
    And no vocabulary named Vocab{run} is listed
    And no vocabulary named Other{run} is listed

  @D8 @D21 @D52 @negative @BLG-err-problem
  Scenario: A query parameter on a create is rejected before the write
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies?unexpected=value" with form fields:
      | field       | value            |
      | name        | Vocab{run}       |
      | description | Description      |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "query" named "unexpected"
    And no vocabulary named Vocab{run} is listed

  @AC_SIMPL-18173_AC6 @D15 @D48 @D51 @negative @BLG-err-problem @API-38
  Scenario: A create without multipart content type gets 415
    Given I am authenticated as "ga-admin"
    When I send "POST" to "/vocabularies" with raw body "{}" and content type application/json
    Then the response status is 415
    And the response is a problem with type "urn:problem-type:simpl:unsupportedMediaType"
    And the response problem title is "Unsupported Media Type"

  @D37 @Q2 @NFR-04
  Scenario: A name of 64 characters and description and changelog of 1000 characters are accepted
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value                                                                 |
      | name        | {name64} |
      | description | {text1000} |
      | changelog   | {text1000} |
    Then the response status is 201
    And the response JSON field "name" is "{name64}"
    And the response JSON field "description" is "{text1000}"
    And the response JSON field "changelog" is "{text1000}"

  @D37 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario: A name of 65 characters is rejected and nothing is stored
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value                                                                 |
      | name        | {name65} |
      | description | Description      |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "name"
    When I send "GET" to "/vocabularies?name={run}"
    Then the response status is 200
    And the response JSON field "total" is 0
    And the response JSON field "items" contains an empty array
    When I send "GET" to "/vocabularies?name={name65}"
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "query" named "name"

  @D37 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario: Text fields over 1000 characters are rejected and nothing is stored
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | {text1001}  |
      | changelog   | Initial version. |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "description"
    And no vocabulary named Vocab{run} is listed

  @D51 @D63 @negative @BLG-err-problem @API-37
  Scenario: Not Acceptable is checked before media type and body shape
    Given I am authenticated as "ga-admin"
    And header "Accept" is "application/xml"
    When I send "POST" to "/vocabularies" with raw body "{}" and content type application/json
    Then the response status is 406
    And the response is a problem with type "urn:problem-type:simpl:notAcceptable"
    And the response problem title is "Not Acceptable"
    And the response has 0 issues

  @D1 @D6 @D19
  Scenario: A CPSV-like Turtle vocabulary needs no seed data
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix cpsv: <https://example.org/cpsv/{run}/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      cpsv:PublicService a skos:Concept ;
        skos:prefLabel "Example public service"@en .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Cpsv{run}        |
      | description | CPSV-like content |
      | changelog   | Initial version. |
    Then the response status is 201
    When I send "GET" to "/vocabularies?name={run}"
    Then the response status is 200
    And the response items are named "Cpsv{run}"
