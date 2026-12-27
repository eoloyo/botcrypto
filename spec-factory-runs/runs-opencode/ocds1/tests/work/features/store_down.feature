Feature: API behaviour when the vocabulary store is unavailable

  @store_down @D44 @E3 @MSV-06 @NFR-07 @D48 @negative @BLG-err-problem @API-45
  Scenario: A list read returns the fixed 503 problem and Retry-After
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/vocabularies" as "ga-viewer"
    Then the response status is "503"
    And the problem type is "urn:problem-type:belgif:serviceUnavailable"
    And the problem title is "Service Unavailable"
    And the problem detail is "The vocabulary store is not available. Retry later."
    And the response header "Retry-After" is "5"
    And the response has no items field

  @store_down @D44 @D8 @MSV-06 @D48 @negative @BLG-err-problem @API-45
  Scenario: A create write returns the fixed 503 problem and Retry-After
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {A}               |
      | description   | Store down        |
      | changelog     | Initial version.  |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "503"
    And the problem type is "urn:problem-type:belgif:serviceUnavailable"
    And the problem title is "Service Unavailable"
    And the problem detail is "The vocabulary store is not available. Retry later."
    And the response header "Retry-After" is "5"

  @store_down @D44 @NFR-07 @MACH-08 @negative
  Scenario: Health reports DOWN when the store does not answer
    Given I am not authenticated
    When I send "GET" to "/health" as "none"
    Then the response status is "503"
    And the response content type is "application/json"
    And the response field "status" is "DOWN"

  @store_down @D51 @D162 @D17 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Authentication fails before the unavailable store is called
    Given I am authenticated as "ga-admin"
    When I send "GET" to "/vocabularies" as "invalid"
    Then the response status is "401"
    And the problem type is "urn:problem-type:simpl:unauthorized"

  @store_down @D51 @D162 @D16 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Role checking fails before the unavailable store is called
    Given I am authenticated as "ga-norole"
    When I send "GET" to "/vocabularies" as "ga-norole"
    Then the response status is "403"
    And the problem type is "urn:problem-type:simpl:forbidden"

  @store_down @D21 @D162 @D48 @negative @BLG-err-problem @API-45
  Scenario: A query error is returned before the unavailable store is called
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/vocabularies?unknown=value" as "ga-viewer"
    Then the response status is "400"
    And the problem has one issue with in "query" and name "unknown"

  @store_down @D51 @D170 @D15 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Media type validation happens before the unavailable store is called
    Given I am authenticated as "ga-admin"
    When I send "POST" to "/vocabularies" with content type "application/json" and body "{}" as "ga-admin"
    Then the response status is "415"
    And the problem type is "urn:problem-type:simpl:unsupportedMediaType"

  @store_down @wip @D44 @MSV-06 @NFR-07 @negative
  Scenario: A slow store read returns 503 after bounded retries
    Given I am authenticated as "ga-viewer"
    And a store that delays every read by more than 10 seconds
    When I send "GET" to "/vocabularies" as "ga-viewer"
    Then the response status is "503"
    And the problem type is "urn:problem-type:belgif:serviceUnavailable"
    And the response header "Retry-After" is "5"
