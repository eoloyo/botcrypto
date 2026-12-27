Feature: Behaviour when the store is down

  @store-down @D44 @NFR-07 @BLG-err-problem @negative
  Scenario: Listing vocabularies with the store down returns 503 with Retry-After
    Given I am authenticated as the administrator
    When I request the vocabulary list
    Then the response is a problem with status 503 and type "urn:problem-type:belgif:serviceUnavailable"
    And the problem title is "Service Unavailable"
    And the problem detail is "The vocabulary store is not available. Retry later."
    And the response header "Retry-After" is "5"

  @store-down @D44 @D8 @negative
  Scenario: Creating a vocabulary with the store down returns 503 with Retry-After
    Given I am authenticated as the administrator
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:StoreDownCreate | |
      | description | Store down | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 503 and type "urn:problem-type:belgif:serviceUnavailable"
    And the problem title is "Service Unavailable"
    And the problem detail is "The vocabulary store is not available. Retry later."
    And the response header "Retry-After" is "5"
    When I read the healthy API vocabulary list with name filter "{name:StoreDownCreate}"
    Then the healthy API list does not contain vocabulary "StoreDownCreate"

  @store-down @D44 @D162 @negative
  Scenario: Reading a vocabulary and searching with the store down returns 503
    Given I am authenticated as the administrator
    When I request the vocabulary "SomeValidName"
    Then the response is a problem with status 503 and type "urn:problem-type:belgif:serviceUnavailable"
    And the response header "Retry-After" is "5"
    When I search internal vocabularies with JSON
      """
      {"items": [{"name": "SomeValidName"}]}
      """
    Then the response is a problem with status 503 and type "urn:problem-type:belgif:serviceUnavailable"
    And the response header "Retry-After" is "5"

  @store-down @D44 @negative
  Scenario: Health reports DOWN with 503 when the store does not answer
    Given I am not authenticated
    When I send a GET request to "/health"
    Then the response status is 503
    And the response content type is "application/json"
    And the health status is "DOWN"

  @store-down @D162 @D149 @D21 @D49 @negative
  Scenario: Query and path validation run before touching the store
    Given I am authenticated as the administrator
    When I send a GET request to "/vocabularies?unexpected=1"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "unexpected"
    When I send a GET request to "/vocabularies/Bad-Name!"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "path" named "vocabularyName"
    When I send a GET request to "/health?unexpected=1"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "unexpected"

  @store-down @D51 @D170 @D162 @negative
  Scenario: Authentication, role, negotiation, media type, size and shape checks run before the store
    Given I am not authenticated
    When I send a POST request to "/vocabularies" with content type "application/json" and body
      """
      {}
      """
    Then the response is a problem with status 401 and type "urn:problem-type:simpl:unauthorized"
    Given I am authenticated as a viewer
    When I send a POST request to "/vocabularies" with content type "application/json" and body
      """
      {}
      """
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"
    Given I am authenticated as the administrator
    When I send a POST request to "/vocabularies" with content type "application/json", Accept "text/html" and body
      """
      {}
      """
    Then the response is a problem with status 406 and type "urn:problem-type:simpl:notAcceptable"
    When I send a POST request to "/vocabularies" with content type "application/json" and body
      """
      {}
      """
    Then the response is a problem with status 415 and type "urn:problem-type:simpl:unsupportedMediaType"
    When I send a multipart POST to "/vocabularies?extra=1" with parts
      | field | value | filename |
      | name | @mapped:StoreDownShape | |
      | description | Store down shape | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "extra"
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:StoreDownLarge | |
      | description | Store down large | |
      | changelog | Initial version. | |
      | vocabularyFile | @large:5242881 | vocab.ttl |
    Then the response is a problem with status 413 and type "urn:problem-type:simpl:payloadTooLarge"
    And the response has exactly one issue in "body" named "vocabularyFile"
