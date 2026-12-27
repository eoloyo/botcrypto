Feature: Concurrent writes and upload slots

  @AC_SIMPL-18173_AC1 @D43 @D82 @D119 @D4 @D3
  Scenario: Four parallel new versions all succeed with distinct versions and numbers
    Given a vocabulary named "ConcurrentVersions" exists
    When I send 4 new versions of "ConcurrentVersions" in parallel
    Then all parallel version creations succeeded with versions 2 to 5
    When I request the version history of "ConcurrentVersions"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 5, totalPages 1
    And the response JSON field "items.0.version" equals "5"
    And the response JSON field "items.0.status" equals "ACTIVE"
    And the response JSON field "items.1.version" equals "4"
    And the response JSON field "items.1.status" equals "DEPRECATED"
    And the response JSON field "items.2.version" equals "3"
    And the response JSON field "items.2.status" equals "DEPRECATED"
    And the response JSON field "items.3.version" equals "2"
    And the response JSON field "items.3.status" equals "DEPRECATED"
    And the response JSON field "items.4.version" equals "1"
    And the response JSON field "items.4.status" equals "DEPRECATED"

  @D43 @D4 @negative
  Scenario: Two overlapping identical status changes give one 200 and one 409
    Given a vocabulary named "ConcurrentPatch" exists
    When I send two identical status changes to vocabulary "ConcurrentPatch" in parallel
    Then the two parallel status changes returned one 200 and one 409
    When I request the vocabulary "ConcurrentPatch"
    Then the response status is 200
    And the response is the vocabulary "ConcurrentPatch" with latest version 1 and status "DEPRECATED"

  @D43 @D37 @D8 @negative
  Scenario: Two overlapping creations of the same name give one 201 and one 409
    When I send two vocabulary creations with the same name "ConcurrentCreate" in parallel
    Then the two parallel creations returned one 201 and one 409
    When I request the vocabulary list with name filter "@mapped:ConcurrentCreate"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 1, totalPages 1
    And the response items contain vocabulary "ConcurrentCreate"

  @D92 @D170 @D119 @Q2 @NFR-04 @negative
  Scenario: A fifth concurrent upload gets the upload slot 503 with Retry-After
    When five vocabulary creations are sent at the same time
    Then four uploads succeeded and the fifth got the upload slot 503

  @D176 @D71 @wip
  Scenario: A status-change receipt older than one hour is removed on a later write
    Given a vocabulary named "ReceiptCleanup" exists
    And a status change receipt can be aged past one hour
    When I patch the status of vocabulary "ReceiptCleanup" to "DEPRECATED"
    And I patch the status of vocabulary "ReceiptCleanup" to "ACTIVE"
    Then the status change receipt is removed after the later write
