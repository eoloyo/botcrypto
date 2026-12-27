Feature: Vocabulary list, filtering, sorting and paging

  @AC_SIMPL-18162_AC1 @AC_SIMPL-18196_AC1 @D25 @D22 @D110 @D111 @D58
  Scenario: The list returns paginated vocabulary metadata for this scenario
    Given a vocabulary named "ListOne" exists with description "First description" and changelog "Initial version."
    And a vocabulary named "ListTwo" exists with description "Second description" and changelog "Initial version."
    And I create a new version of "ListOne" with description "Latest ListOne description" and changelog "Second change"
    When I request the vocabulary list for this scenario
    Then the response status is 200
    And the response content type is "application/json"
    And the response has paging page 1, pageSize 20, total 2, totalPages 1
    And the response paging link "self" is present
    And the response paging link "first" is present
    And the response paging link "last" is present
    And the response paging link "prev" is absent
    And the response paging link "next" is absent
    And every paging link carries page and pageSize as its first two parameters
    And the response items are ordered by "name" ascending
    And the response JSON field "items.0.name" equals "@mapped:ListOne"
    And the response JSON field "items.0.href" equals "/vocabularies/@mapped:ListOne"
    And the response JSON field "items.0.contentHref" equals "{contentBase}/content/@mapped:ListOne"
    And the response JSON field "items.0.version" equals "2"
    And the response JSON field "items.0.status" equals "ACTIVE"
    And the response JSON field "items.0.description" equals "Latest ListOne description"
    And the response JSON field "items.0.createdBy" equals "{adminEmail}"
    And the response JSON field "items.0.creationDate" matches "^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$"
    And the response JSON field "items.0.lastUpdateDate" matches "^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$"
    And the response JSON field "items.1.description" equals "Second description"
    And the response JSON field "items.1.version" equals "1"
    And the response items contain vocabulary "ListTwo"

  @AC_SIMPL-18162_AC2 @D22 @D21 @BLG-err-problem @negative
  Scenario: The list rejects wrong pagination
    Given I am authenticated as the administrator
    When I send a GET request to "/vocabularies?page=0"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "page"
    And the response JSON field "items" is absent

  @AC_SIMPL-18162_AC3 @D17 @D16 @BLG-err-problem @negative
  Scenario: The list rejects a user without a vocabulary role
    Given I am authenticated as a user without a role
    When I request the vocabulary list
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"
    And the response JSON field "items" is absent

  @AC_SIMPL-18162_AC4 @D179 @wip
  Scenario: The list reports an internal error with details (fault injection record)
    Given a store internal error is injected
    When I request the vocabulary list for this scenario
    Then the response is a problem with status 500 and type "urn:problem-type:belgif:internalServerError"

  @AC_SIMPL-18164_AC1 @D19 @D54
  Scenario: The name filter is a case-insensitive contains match
    Given a vocabulary with raw name "A{run}MidBeta" exists
    And a vocabulary with raw name "Z{run}MidAlpha" exists
    And a vocabulary with raw name "Z{run}Other" exists
    When I request the vocabulary list with name filter "{run}mid"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 2, totalPages 1
    And the response JSON field "items.0.name" equals "A{run}MidBeta"
    And the response JSON field "items.1.name" equals "Z{run}MidAlpha"
    When I request the vocabulary list with name filter "{run}MID"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 2, totalPages 1
    And the response JSON field "items.0.name" equals "A{run}MidBeta"
    And the response JSON field "items.1.name" equals "Z{run}MidAlpha"

  @AC_SIMPL-18164_AC2 @D22 @D59 @D111
  Scenario: A filter with no matches returns an empty successful result
    When I request the vocabulary list with name filter "{run}NoSuchSuffix"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 0, totalPages 0
    And the response JSON array "items" has 0 items
    And the response paging link "self" is present
    And the response paging link "first" is present
    And the response paging link "last" is absent
    And the response paging link "prev" is absent
    And the response paging link "next" is absent
    And every paging link carries page and pageSize as its first two parameters

  @AC_SIMPL-18164_AC1 @D3 @D25
  Scenario: The status filter returns active or deprecated vocabularies
    Given a vocabulary named "StatusActive" exists
    And a vocabulary named "StatusDeprecated" exists
    And vocabulary "StatusDeprecated" has status "DEPRECATED"
    When I request the vocabulary list for this scenario with query "status=DEPRECATED"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 1, totalPages 1
    And the response items contain vocabulary "StatusDeprecated"
    And the response items do not contain vocabulary "StatusActive"
    When I request the vocabulary list for this scenario with query "status=ACTIVE"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 1, totalPages 1
    And the response items contain vocabulary "StatusActive"
    And the response items do not contain vocabulary "StatusDeprecated"

  @AC_SIMPL-18164_AC1 @AC_SIMPL-18164_AC4 @D20 @D110 @D130 @D168 @D58 @negative
  Scenario: Date filters accept a day and a UTC date-time and reject invalid values
    Given a vocabulary named "DateFilter" exists
    And 1200 milliseconds pass
    And a vocabulary named "DateFilterOther" exists
    When I request the vocabulary list for this scenario with the creationDate day of "DateFilter"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 2, totalPages 1
    And the response items contain vocabulary "DateFilter"
    And the response items contain vocabulary "DateFilterOther"
    When I request the vocabulary list for this scenario with the creationDate date-time of "DateFilter" without offset
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 1, totalPages 1
    And the response items contain vocabulary "DateFilter"
    And the response items do not contain vocabulary "DateFilterOther"
    When I request the vocabulary list for this scenario with the creationDate date-time of "DateFilter" plus one second
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 0, totalPages 0
    When I request the vocabulary list for this scenario with the creationDate day of "DateFilter" plus one day
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 0, totalPages 0
    When I request the vocabulary list for this scenario with the creationDate date-time of "DateFilter" with offset "+01:00"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 1, totalPages 1
    And the response items contain vocabulary "DateFilter"
    When I request the vocabulary list for this scenario with the lastUpdated day of "DateFilter"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 2, totalPages 1
    And the response items contain vocabulary "DateFilter"
    And the response items contain vocabulary "DateFilterOther"
    When I request the vocabulary list for this scenario with the lastUpdated date-time of "DateFilter"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 1, totalPages 1
    And the response items contain vocabulary "DateFilter"
    And the response items do not contain vocabulary "DateFilterOther"
    When I request the vocabulary list for this scenario with the lastUpdated date-time of "DateFilter" with offset "+01:00"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 1, totalPages 1
    And the response items contain vocabulary "DateFilter"
    When I request the vocabulary list for this scenario with the lastUpdated date-time of "DateFilter" plus one second
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 0, totalPages 0
    When I request the vocabulary list for this scenario with the lastUpdated day of "DateFilter" plus one day
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 0, totalPages 0
    When I request the vocabulary list for this scenario with query "creationDate=2026-13-45"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "creationDate"
    When I request the vocabulary list for this scenario with query "creationDate=2026-01-01T00:00:00+19:00"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "creationDate"
    When I request the vocabulary list for this scenario with query "lastUpdated=not-a-date"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "lastUpdated"
    When I request the vocabulary list for this scenario with query "lastUpdated=2026-01-01T00:00:00+19:00"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "lastUpdated"
  @AC_SIMPL-18164_AC4 @AC_SIMPL-18162_AC2 @D21 @D19 @D22 @D112 @D138 @D91 @negative
  Scenario: Invalid filter, sort and paging values are rejected
    Given I am authenticated as the administrator
    When I send a GET request to "/vocabularies?sort=bad"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "sort"
    When I send a GET request to "/vocabularies?status=UNKNOWN"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "status"
    When I request the vocabulary list with name filter "bad-name!"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "name"
    When I send a GET request to "/vocabularies?page=abc"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "page"
    When I send a GET request to "/vocabularies?page=2.0"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "page"
    When I send a GET request to "/vocabularies?page=1&page=2"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "query" named "page"

  @AC_SIMPL-18164_AC1 @AC_SIMPL-18164_AC3 @D22 @D23 @D58 @D91 @Q2
  Scenario: Paging limits accept the limit and reject one above
    Given a vocabulary named "LimitList" exists
    When I request the vocabulary list for this scenario with query "pageSize=100"
    Then the response status is 200
    And the response has paging page 1, pageSize 100, total 1, totalPages 1
    When I request the vocabulary list for this scenario with query "pageSize=1"
    Then the response status is 200
    And the response has paging page 1, pageSize 1, total 1, totalPages 1
    When I request the vocabulary list for this scenario with query "pageSize=0"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "pageSize"
    When I request the vocabulary list for this scenario with query "pageSize=101"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "pageSize"
    When I request the vocabulary list for this scenario with query "page=1"
    Then the response status is 200
    When I request the vocabulary list for this scenario with query "page=2147483648"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "page"

  @AC_SIMPL-18164_AC1 @AC_SIMPL-18164_AC3 @D23 @D58
  Scenario: Name sorting compares by code point and reverses on demand
    Given a vocabulary named "AZ" exists
    And a vocabulary named "Ab" exists
    When I request the vocabulary list for this scenario with query "sort=name"
    Then the response status is 200
    And the response JSON field "items.0.name" equals "@mapped:AZ"
    And the response JSON field "items.1.name" equals "@mapped:Ab"
    When I request the vocabulary list for this scenario with query "sort=-name"
    Then the response status is 200
    And the response JSON field "items.0.name" equals "@mapped:Ab"
    And the response JSON field "items.1.name" equals "@mapped:AZ"

  @AC_SIMPL-18164_AC1 @D23 @D128 @D58
  Scenario: Status and date sorting use the decided order and tie-breaker
    Given a vocabulary named "SortOne" exists
    And 1200 milliseconds pass
    And a vocabulary named "SortTwo" exists
    And 1200 milliseconds pass
    And a vocabulary named "SortThree" exists
    And vocabulary "SortTwo" has status "DEPRECATED"
    When I request the vocabulary list for this scenario with query "sort=status"
    Then the response status is 200
    And the response JSON field "items.0.name" equals "@mapped:SortOne"
    And the response JSON field "items.1.name" equals "@mapped:SortThree"
    And the response JSON field "items.2.name" equals "@mapped:SortTwo"
    When I request the vocabulary list for this scenario with query "sort=-status"
    Then the response status is 200
    And the response JSON field "items.0.name" equals "@mapped:SortTwo"
    And the response JSON field "items.1.name" equals "@mapped:SortOne"
    And the response JSON field "items.2.name" equals "@mapped:SortThree"
    When I request the vocabulary list for this scenario with query "sort=creationDate"
    Then the response status is 200
    And the response JSON field "items.0.name" equals "@mapped:SortOne"
    And the response JSON field "items.1.name" equals "@mapped:SortTwo"
    And the response JSON field "items.2.name" equals "@mapped:SortThree"
    When I request the vocabulary list for this scenario with query "sort=-creationDate"
    Then the response status is 200
    And the response JSON field "items.0.name" equals "@mapped:SortThree"
    And the response JSON field "items.1.name" equals "@mapped:SortTwo"
    And the response JSON field "items.2.name" equals "@mapped:SortOne"

  @AC_SIMPL-18164_AC1 @D23 @D160 @D25
  Scenario: Last updated sorting follows a status change
    Given a vocabulary named "LastA" exists
    And a vocabulary named "LastB" exists
    And 1200 milliseconds pass
    And vocabulary "LastA" has status "DEPRECATED"
    When I request the vocabulary list for this scenario with query "sort=lastUpdated"
    Then the response status is 200
    And the response JSON field "items.0.name" equals "@mapped:LastB"
    And the response JSON field "items.1.name" equals "@mapped:LastA"
    When I request the vocabulary list for this scenario with query "sort=-lastUpdated"
    Then the response status is 200
    And the response JSON field "items.0.name" equals "@mapped:LastA"
    And the response JSON field "items.1.name" equals "@mapped:LastB"

  @AC_SIMPL-18164_AC3 @D22 @D59 @D78 @D110 @D111
  Scenario: Pagination keeps sorting and filters in every link
    Given a vocabulary named "PageA" exists
    And a vocabulary named "PageB" exists
    And a vocabulary named "PageC" exists
    When I request the vocabulary list for this scenario with query "sort=name&page=1&pageSize=2"
    Then the response status is 200
    And the response has paging page 1, pageSize 2, total 3, totalPages 2
    And the response JSON field "items.0.name" equals "@mapped:PageA"
    And the response JSON field "items.1.name" equals "@mapped:PageB"
    And the response paging link "prev" is absent
    And the response paging link "next" is present
    And the response paging link "last" is present
    And every paging link carries page and pageSize as its first two parameters
    And every paging link keeps parameter "name" with value "{run}"
    And every paging link keeps parameter "sort" with value "name"
    When I request the vocabulary list for this scenario with query "sort=name&page=2&pageSize=2"
    Then the response status is 200
    And the response has paging page 2, pageSize 2, total 3, totalPages 2
    And the response JSON field "items.0.name" equals "@mapped:PageC"
    And the response JSON array "items" has 1 items
    And the response paging link "prev" is present
    And the response paging link "next" is absent
    When I request the vocabulary list for this scenario with query "sort=name&page=3&pageSize=2"
    Then the response status is 200
    And the response has paging page 3, pageSize 2, total 3, totalPages 2
    And the response JSON array "items" has 0 items
    And the response paging link "prev" equals "/vocabularies?page=2&pageSize=2&name={run}&sort=name"
    And the response paging link "next" is absent

  @AC_SIMPL-18164_AC4 @D21 @D52 @D162 @negative
  Scenario: An unknown query parameter is rejected on the list
    Given I am authenticated as the administrator
    When I send a GET request to "/vocabularies?unexpected=1"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "query" named "unexpected"
    And the response JSON field "items" is absent
