Feature: Respond when the vocabulary store is unavailable

  @store-down @D44 @NFR-07 @MACH-08 @negative
  Scenario: Health reports DOWN when the store does not answer
    Given I am not authenticated
    When I send "GET" to "/health"
    Then the response status is 503
    And the response content type is "application/json"
    And the response JSON field "status" is "DOWN"

  @store-down @D44 @D48 @NFR-07 @negative @BLG-err-problem @BLG-err-sanit
  Scenario: A list read returns the decided store unavailable problem
    Given I am authenticated as "ga-admin"
    When I send "GET" to "/vocabularies"
    Then the response status is 503
    And the response is a problem with type "urn:problem-type:belgif:serviceUnavailable"
    And the response problem title is "Service Unavailable"
    And the response problem detail is "The vocabulary store is not available. Retry later."
    And the response header "Retry-After" is "5"
    And the response JSON field "items" has no value

  @store-down @D44 @D48 @negative @BLG-err-problem @BLG-err-sanit
  Scenario: A create returns the decided store unavailable problem
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Vocab{run}       |
      | description | Store down       |
      | changelog   | Initial version. |
    Then the response status is 503
    And the response is a problem with type "urn:problem-type:belgif:serviceUnavailable"
    And the response problem title is "Service Unavailable"
    And the response problem detail is "The vocabulary store is not available. Retry later."
    And the response header "Retry-After" is "5"

  @store-down @D103 @D134 @D44 @negative @BLG-err-problem
  Scenario: An open store circuit breaker answers at once
    Given I am authenticated as "ga-admin"
    And I send 10 list reads to prime the store breaker
    When I send "GET" to "/vocabularies"
    Then the response status is 503
    And the response is a problem with type "urn:problem-type:belgif:serviceUnavailable"
    And the response header "Retry-After" is "5"
    And the response took at most 1.0 seconds

  @store-down @D44 @D162 @negative @BLG-err-problem
  Scenario: A query error is returned without touching the unavailable store
    Given I am authenticated as "ga-admin"
    When I send "GET" to "/vocabularies?unexpected=value"
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "query" named "unexpected"

  @store-down @D17 @D44 @negative @BLG-err-problem
  Scenario: Authentication still precedes the store call
    Given I am not authenticated
    When I send "GET" to "/vocabularies"
    Then the response status is 401
    And the response is a problem with type "urn:problem-type:simpl:unauthorized"
