Feature: Query vocabulary metadata, history, content and search results

  @AC_SIMPL-18162_AC1 @AC_SIMPL-18164_AC3 @D22 @D23 @D25 @D58 @D59 @D78 @D110 @D111 @BLG-col-paging
  Scenario: A filtered and sorted list returns consistent pages and complete links
    Given I am authenticated as "ga-admin"
    And vocabularies "Alpha{run},Beta{run},Gamma{run}" exist
    When I send "GET" to "/vocabularies?name={run}&pageSize=2&sort=name"
    Then the response status is 200
    And the response content type is "application/json"
    And the response JSON field "page" is 1
    And the response JSON field "pageSize" is 2
    And the response JSON field "total" is 3
    And the response JSON field "totalPages" is 2
    And the response items are named "Alpha{run},Beta{run}"
    And the response JSON field "items.0.version" is 1
    And the response JSON field "items.0.description" is "Description of Alpha{run}"
    And the response JSON field "items.0.status" is "ACTIVE"
    And the response JSON field "items.0.createdBy" is "ga-admin@example.com"
    And the response JSON field "items.0.creationDate" has a value matching "[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z"
    And the response JSON field "items.0.lastUpdateDate" has a value matching "[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z"
    And the response page totals are consistent
    And every paging link contains page and pageSize
    And every paging link preserves "name" as "{run}"
    And every paging link preserves "sort" as "name"
    And the response JSON field "next" is "/vocabularies?page=2&pageSize=2&name={run}&sort=name"
    And the response JSON field "last" is "/vocabularies?page=2&pageSize=2&name={run}&sort=name"
    When I send "GET" to "/vocabularies?name={run}&pageSize=2&sort=name&page=2"
    Then the response status is 200
    And the response items are named "Gamma{run}"
    And the response JSON field "prev" is "/vocabularies?page=1&pageSize=2&name={run}&sort=name"
    And the response JSON field "next" has no link
    When I send "GET" to "/vocabularies?name={run}&pageSize=2&sort=name&page=99"
    Then the response status is 200
    And the response JSON field "items" contains an empty array
    And the response JSON field "total" is 3
    And the response JSON field "totalPages" is 2
    And the response JSON field "prev" is "/vocabularies?page=2&pageSize=2&name={run}&sort=name"

  @AC_SIMPL-18162_AC2 @D22 @D91 @D112 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario Outline: Wrong pagination values are rejected
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    When I send "GET" to "/vocabularies?<query>"
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "query" named "<parameter>"
    And the response JSON field "items" has no value

    Examples:
      | query            | parameter |
      | page=0           | page      |
      | page=2.0         | page      |
      | page=2147483648  | page      |
      | pageSize=0       | pageSize  |
      | pageSize=101     | pageSize  |
      | pageSize=1e1     | pageSize  |

  @D22 @D59 @D91 @Q2 @NFR-04
  Scenario: Maximum page size and int32 page number are accepted
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    When I send "GET" to "/vocabularies?name={run}&pageSize=100"
    Then the response status is 200
    And the response JSON field "pageSize" is 100
    And the response JSON field "total" is 1
    When I send "GET" to "/vocabularies?name={run}&page=2147483647&pageSize=100"
    Then the response status is 200
    And the response JSON field "items" contains an empty array
    And the response JSON field "total" is 1
    And the response JSON field "prev" is "/vocabularies?page=1&pageSize=100&name={run}"

  @AC_SIMPL-18162_AC3 @D16 @D17 @negative @BLG-err-problem
  Scenario: A user without a role cannot read the vocabulary list
    Given I am authenticated as "ga-norole"
    When I send "GET" to "/vocabularies"
    Then the response status is 403
    And the response is a problem with type "urn:problem-type:simpl:forbidden"
    And the response problem title is "Forbidden"
    And the response JSON field "items" has no value

  @AC_SIMPL-18162_AC4 @D179 @wip @negative
  Scenario: An internal list error returns 500 with problem details
    Given I am authenticated as "ga-admin"
    When I send "GET" to "/vocabularies"
    Then the response status is 500
    And the response is a problem with type "urn:problem-type:belgif:internalServerError"
    And the response JSON field "items" has no value

  @AC_SIMPL-18164_AC1 @D19 @D23 @D54 @D128
  Scenario Outline: Supported list sorts use the decided field order and name tie-break
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Alpha{run}" exists
    And I wait 1.1 seconds
    And a vocabulary "Beta{run}" exists
    And I wait 1.1 seconds
    And a vocabulary "Gamma{run}" exists
    And I wait 1.1 seconds
    And vocabulary "Beta{run}" is changed to vocabulary status "DEPRECATED"
    When I send "GET" to "/vocabularies?name={run}&sort=<sort>"
    Then the response status is 200
    And the response JSON field "total" is 3
    And the response items are sorted by "<field>" "<direction>"
    And the response items are named "<order>"
    And the response item "Alpha{run}" has status "ACTIVE"
    And the response item "Beta{run}" has status "DEPRECATED"
    And the response item "Gamma{run}" has status "ACTIVE"
    And the response item dates are distinct

    Examples:
      | sort          | field          | direction  | order                                  |
      | name          | name           | ascending  | Alpha{run},Beta{run},Gamma{run}        |
      | -name         | name           | descending | Gamma{run},Beta{run},Alpha{run}        |
      | status        | status         | ascending  | Alpha{run},Gamma{run},Beta{run}        |
      | -status       | status         | descending | Beta{run},Alpha{run},Gamma{run}        |
      | creationDate  | creationDate   | ascending  | Alpha{run},Beta{run},Gamma{run}        |
      | -creationDate | creationDate   | descending | Gamma{run},Beta{run},Alpha{run}        |
      | lastUpdated   | lastUpdateDate | ascending  | Alpha{run},Gamma{run},Beta{run}        |
      | -lastUpdated  | lastUpdateDate | descending | Beta{run},Gamma{run},Alpha{run}        |

  @AC_SIMPL-18164_AC1 @D3 @D23
  Scenario: Status filters return only matching vocabulary statuses
    Given I am authenticated as "ga-viewer"
    And vocabularies "Alpha{run},Beta{run},Gamma{run}" exist
    And vocabulary "Beta{run}" is changed to vocabulary status "DEPRECATED"
    When I send "GET" to "/vocabularies?name={run}&status=ACTIVE"
    Then the response status is 200
    And the response JSON field "total" is 2
    And the response items are named "Alpha{run},Gamma{run}"
    And the response item "Alpha{run}" has status "ACTIVE"
    And the response item "Gamma{run}" has status "ACTIVE"
    When I send "GET" to "/vocabularies?name={run}&status=DEPRECATED"
    Then the response status is 200
    And the response JSON field "total" is 1
    And the response items are named "Beta{run}"
    And the response item "Beta{run}" has status "DEPRECATED"

  @AC_SIMPL-18164_AC1 @D22 @D23 @D58
  Scenario: Default paging and code-point name order are used
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Ab{run}" exists
    And a vocabulary "AZ{run}" exists
    When I send "GET" to "/vocabularies?name={run}"
    Then the response status is 200
    And the response JSON field "page" is 1
    And the response JSON field "pageSize" is 20
    And the response JSON field "total" is 2
    And the response JSON field "totalPages" is 1
    And the response items are named "AZ{run},Ab{run}"

  @D54 @D66 @negative @BLG-err-problem
  Scenario: Internal paths use the exact stored name case
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Health{run}" exists
    When I send "GET" to "/vocabularies/HEALTH{run}"
    Then the response status is 404
    And the response is a problem with type "urn:problem-type:belgif:resourceNotFound"
    And the response problem detail is "Vocabulary with name 'HEALTH{run}' was not found."
    And the response has one issue in "path" named "vocabularyName"

  @AC_SIMPL-18164_AC1 @D19
  Scenario: The name filter is case-insensitive and matches contained text
    Given I am authenticated as "ga-viewer"
    And vocabularies "Alpha{run},Beta{run}" exist
    When I send "GET" to "/vocabularies?name=lpha{run}"
    Then the response status is 200
    And the response items are named "Alpha{run}"
    When I send "GET" to "/vocabularies?name={run}"
    Then the response status is 200
    And the response JSON field "total" is 2

  @AC_SIMPL-18164_AC1 @D20 @D58
  Scenario: Creation and last update filters accept a UTC day and an exact second
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Vocab{run}" exists
    When I filter vocabularies by creation date of "Vocab{run}"
    Then the response status is 200
    And the response items are named "Vocab{run}"
    When I filter vocabularies by exact creation time of "Vocab{run}"
    Then the response status is 200
    And the response items are named "Vocab{run}"
    When I filter vocabularies by last update date of "Vocab{run}"
    Then the response status is 200
    And the response items are named "Vocab{run}"

  @D20 @D168
  Scenario: A raw plus sign in a date-time is an offset rather than a space
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Vocab{run}" exists
    When I filter vocabularies by creation time with a raw plus offset of "Vocab{run}"
    Then the response status is 200
    And the response items are named "Vocab{run}"

  @D20 @D110 @D130 @D168 @negative @BLG-err-problem
  Scenario Outline: Invalid filter values are rejected
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    When I send "GET" to "/vocabularies?<query>"
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "query" named "<parameter>"

    Examples:
      | query                                   | parameter    |
      | creationDate=2026-02-30                 | creationDate |
      | lastUpdated=2026-01-01T00:00:00+19:00 | lastUpdated  |
      | name=bad_name                           | name         |
      | name=Bad+Name                           | name         |

  @D20 @D110
  Scenario: A date-time without an offset is accepted as UTC
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    When I filter vocabularies by exact creation time without offset of "Vocab{run}"
    Then the response status is 200
    And the response JSON field "total" is 1
    And the response items are named "Vocab{run}"
    And the response page totals are consistent

  @AC_SIMPL-18164_AC2 @D22
  Scenario: A filter with no matches returns a successful empty page
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Vocab{run}" exists
    When I send "GET" to "/vocabularies?name=Missing{run}"
    Then the response status is 200
    And the response JSON field "items" contains an empty array
    And the response JSON field "total" is 0
    And the response JSON field "totalPages" is 0
    And the response page totals are consistent
    And the response JSON field "last" has no value
    And the response JSON field "prev" has no link

  @AC_SIMPL-18164_AC4 @D21 @D52 @D138 @negative @BLG-err-problem @BLG-req-valid
  Scenario Outline: Unsupported and repeated query parameters are rejected
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    When I send "GET" to "/vocabularies?<query>"
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "query" named "<parameter>"
    And the response JSON field "items" has no value

    Examples:
      | query             | parameter |
      | sort=unknown      | sort      |
      | status=UNKNOWN    | status    |
      | unknown=value     | unknown   |
      | page=1&page=2     | page      |

  @AC_SIMPL-18166_AC1 @D26 @D27 @D29 @D70 @D116 @D165 @API-36
  Scenario: Full version details include metadata and the exact vocabulary content
    Given I am authenticated as "ga-viewer"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ;
        skos:prefLabel "Download test"@en .
      """
    And a vocabulary "Vocab{run}" exists from the request file with description "Full details"
    When I read version 1 of "Vocab{run}"
    Then the response status is 200
    And the response JSON field "name" is "Vocab{run}"
    And the response JSON field "version" is 1
    And the response JSON field "description" is "Full details"
    And the response JSON field "changelog" is "Initial version."
    And the response JSON field "status" is "ACTIVE"
    And the response JSON field "createdBy" is "ga-admin@example.com"
    And the response JSON field "href" is "/vocabularies/Vocab{run}/versions/1"
    And the response JSON field "latestVersionHref" is "/vocabularies/Vocab{run}/versions/1"
    And the response JSON field "contentHref" is "{contentBase}/content/Vocab{run}/versions/1"
    When I download version 1 of "Vocab{run}"
    Then the response status is 200
    And the response content type is "text/turtle"
    And the response header "Content-Disposition" is "attachment; filename=\"Vocab{run}-v1.ttl\""
    And the downloaded content equals the request file

  @AC_SIMPL-18166_AC2 @D55 @negative @BLG-err-problem
  Scenario: An unknown version gets the decided version not-found text
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Vocab{run}" exists
    When I read version 99 of "Vocab{run}"
    Then the response status is 404
    And the response is a problem with type "urn:problem-type:belgif:resourceNotFound"
    And the response problem detail is "Version 99 of vocabulary 'Vocab{run}' was not found."

  @D49 @D91 @D112 @D116 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario Outline: Invalid version path values get 400
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    When I send "GET" to "/vocabularies/Vocab{run}/versions/<version>"
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "path" named "version"
    And the issue named "version" has type "urn:problem-type:belgif:input-validation:schemaViolation" and is in "path"

    Examples:
      | version    |
      | 0          |
      | 2.0        |
      | +2         |
      | 2147483648 |

  @D49 @D91 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario: The maximum int32 version is a valid path value but is not stored
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    When I send "GET" to "/vocabularies/Vocab{run}/versions/2147483647"
    Then the response status is 404
    And the response is a problem with type "urn:problem-type:belgif:resourceNotFound"
    And the response problem detail is "Version 2147483647 of vocabulary 'Vocab{run}' was not found."

  @AC_SIMPL-18168_AC1 @D23 @D26 @D154 @D196
  Scenario: Version history is newest first and status sorts use version descending ties
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Vocab{run}" has 3 versions
    When I read the history of "Vocab{run}"
    Then the response status is 200
    And the response JSON field "total" is 3
    And the response JSON field "items.0.version" is 3
    And the response JSON field "items.1.version" is 2
    And the response JSON field "items.2.version" is 1
    And the response JSON field "items.0.changelog" has a value
    And the response JSON field "items.0.createdBy" is "ga-admin@example.com"
    And the response JSON field "items.2.latestVersionHref" is "/vocabularies/Vocab{run}/versions/3"
    When I send "GET" to "/vocabularies/Vocab{run}/versions?sort=name"
    Then the response JSON field "items.0.version" is 3
    And the response JSON field "items.2.version" is 1
    When I send "GET" to "/vocabularies/Vocab{run}/versions?sort=-name"
    Then the response JSON field "items.0.version" is 3
    And the response JSON field "items.2.version" is 1
    When I send "GET" to "/vocabularies/Vocab{run}/versions?sort=status"
    Then the response JSON field "items.0.version" is 3
    And the response JSON field "items.1.version" is 2
    And the response JSON field "items.2.version" is 1
    When I send "GET" to "/vocabularies/Vocab{run}/versions?sort=-status"
    Then the response JSON field "items.0.version" is 2
    And the response JSON field "items.1.version" is 1
    And the response JSON field "items.2.version" is 3

  @AC_SIMPL-18168_AC2 @D24 @D66 @D204 @negative @BLG-err-problem
  Scenario: History for an unknown vocabulary gets the decided 404
    Given I am authenticated as "ga-viewer"
    When I read the history of "Missing{run}"
    Then the response status is 404
    And the response is a problem with type "urn:problem-type:belgif:resourceNotFound"
    And the response problem detail is "Vocabulary with name 'Missing{run}' was not found."
    And the response has one issue in "path" named "vocabularyName"

  @D5 @D29 @D70
  Scenario: Latest means highest number even when that version is DEPRECATED
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    And a vocabulary "Vocab{run}" exists from the request file with description "Version one"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/second/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ;
        skos:prefLabel "Second content"@en .
      """
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value         |
      | description | Version two   |
      | changelog   | Second change. |
    Then the response status is 201
    When I send "PATCH" to "/vocabularies/Vocab{run}/versions/2" with JSON:
      """
      {"status": "DEPRECATED"}
      """
    Then the response status is 200
    When I read vocabulary "Vocab{run}"
    Then the response JSON field "version" is 2
    And the response JSON field "status" is "ACTIVE"
    When I read version 1 of "Vocab{run}"
    Then the response JSON field "latestVersionHref" is "/vocabularies/Vocab{run}/versions/2"
    When I download the latest content of "Vocab{run}"
    Then the response status is 200
    And the response content type is "text/turtle"
    And the response header "Content-Disposition" is "attachment; filename=\"Vocab{run}.ttl\""
    And the downloaded content equals the request file

  @D38 @D68 @D153 @D184 @D205
  Scenario: Internal search preserves request order, removes repeats and omits missing references
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Vocab{run}" has 2 versions
    And vocabulary "Vocab{run}" is changed to vocabulary status "DEPRECATED"
    When I send "POST" to "/vocabularies/searches" with JSON:
      """
      {"items": [
        {"name": "Vocab{run}"},
        {"name": "Vocab{run}"},
        {"name": "Vocab{run}", "version": 1},
        {"name": "Vocab{run}", "version": 1},
        {"name": "Vocab{run}", "version": 2},
        {"name": "Missing{run}"},
        {"name": "Vocab{run}", "version": 99}
      ]}
      """
    Then the response status is 200
    And the response JSON field "page" is 1
    And the response JSON field "pageSize" is 100
    And the response JSON field "total" is 3
    And the response JSON field "totalPages" is 1
    And the response has no paging links
    And the response JSON field "items.0.name" is "Vocab{run}"
    And the response JSON field "items.0.version" is 2
    And the response JSON field "items.0.latest" is true
    And the response JSON field "items.0.status" is "DEPRECATED"
    And the response JSON field "items.0.href" is "/vocabularies/Vocab{run}/versions/2"
    And the response JSON field "items.1.version" is 1
    And the response JSON field "items.1.latest" is false
    And the response JSON field "items.1.status" is "DEPRECATED"
    And the response JSON field "items.2.version" is 2
    And the response JSON field "items.2.latest" is false
    And the response JSON field "items.2.status" is "ACTIVE"

  @D38 @D54 @D153
  Scenario: Internal search names are exact and an empty result has zero total pages
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Vocab{run}" exists
    When I send "POST" to "/vocabularies/searches" with JSON:
      """
      {"items": [{"name": "VOCAB{run}"}]}
      """
    Then the response status is 200
    And the response JSON field "items" contains an empty array
    And the response JSON field "total" is 0
    And the response JSON field "totalPages" is 0
    And the response has no paging links

  @D38 @Q2 @NFR-04
  Scenario: One hundred internal search items are accepted
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Vocab{run}" exists
    When I send "POST" to "/vocabularies/searches" with JSON:
      """
      {items100}
      """
    Then the response status is 200
    And the response JSON field "total" is 1
    And the response JSON field "totalPages" is 1

  @D38 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario: More than 100 internal search items are rejected
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Vocab{run}" exists
    When I send "POST" to "/vocabularies/searches" with JSON:
      """
      {items101}
      """
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "items"

  @D38 @D68 @D182 @D205 @negative @BLG-err-problem
  Scenario Outline: Invalid internal search bodies name the exact input
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/vocabularies/searches" with JSON:
      """
      <payload>
      """
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "<issue>"

    Examples:
      | payload                              | issue             |
      | {"items": []}                       | items             |
      | {"items": [{"name": "lower"}]}     | items[0].name     |
      | {"items": [{"name": "Vocab", "version": 0}]} | items[0].version |
      | {"items": [{"name": "Vocab", "extra": 1}]} | items[0].extra |
      | {}                                    | items             |
