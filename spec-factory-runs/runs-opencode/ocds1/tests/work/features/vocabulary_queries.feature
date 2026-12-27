Feature: Vocabulary lists, details, history, downloads and searches

  @AC_SIMPL-18162_AC1 @D22 @D25 @D58 @D78 @D110 @D111
  Scenario: The vocabulary list returns a page of complete metadata
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send "GET" to "/vocabularies?name={A}" as "ga-viewer"
    Then the response status is "200"
    And the response field "page" is the integer "1"
    And the response field "pageSize" is the integer "20"
    And the response field "total" is the integer "1"
    And the response field "totalPages" is the integer "1"
    And the response field "items.0.name" is "{A}"
    And the response field "items.0.version" is the integer "1"
    And the response field "items.0.description" is "Version one"
    And the response field "items.0.status" is "ACTIVE"
    And the response field "items.0.createdBy" is "ga-admin@example.com"
    And the response field "items.0.creationDate" is a UTC timestamp
    And the response field "items.0.lastUpdateDate" is a UTC timestamp
    And the paging link "self" is "/vocabularies?page=1&pageSize=20&name={A}"
    And the paging link "first" is "/vocabularies?page=1&pageSize=20&name={A}"
    And the paging link "last" is "/vocabularies?page=1&pageSize=20&name={A}"
    And the paging link "prev" is absent
    And the paging link "next" is absent

  @AC_SIMPL-18162_AC2 @Q2 @NFR-04 @D22 @D91 @D112 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: Wrong pagination values get 400 and no metadata
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/vocabularies?<query>" as "ga-viewer"
    Then the response status is "400"
    And the problem has one issue with in "query" and name "<issue>"
    And the response has no items field
    Examples:
      | query          | issue    |
      | page=0         | page     |
      | page=abc       | page     |
      | page=2.0       | page     |
      | page=2147483648 | page     |
      | pageSize=0     | pageSize |
      | pageSize=101   | pageSize |
      | pageSize=1e1   | pageSize |
      | pageSize=2147483648 | pageSize |

  @Q2 @NFR-04 @D22
  Scenario Outline: Minimum and maximum page sizes are accepted
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send "GET" to "/vocabularies?name={run}&page=1&pageSize=<size>" as "ga-viewer"
    Then the response status is "200"
    And the response field "pageSize" is the integer "<size>"
    Examples:
      | size |
      | 1    |
      | 100  |

  @AC_SIMPL-18162_AC3 @D16 @D17 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: A user without either role cannot read the vocabulary list
    Given I am authenticated as "ga-norole"
    When I send "GET" to "/vocabularies" as "ga-norole"
    Then the response status is "403"
    And the problem type is "urn:problem-type:simpl:forbidden"
    And the response has no items field

  @AC_SIMPL-18162_AC4 @D179 @D48 @wip @negative @BLG-err-problem @API-45
  Scenario: An internal list error returns 500 with a problem and no metadata
    Given the API is forced to return an internal server error
    When I send "GET" to "/vocabularies" as "ga-viewer"
    Then the response status is "500"
    And the problem type is "urn:problem-type:belgif:internalServerError"
    And the problem detail is "Internal Server Error"
    And the response has no items field

  @AC_SIMPL-18164_AC1 @D19 @D168
  Scenario: The name filter is a case-insensitive contains match
    Given a vocabulary "Alpha" with description "Version one" and changelog "Initial version."
    And a vocabulary "Beta" with description "Version one" and changelog "Initial version."
    When I send "GET" to "/vocabularies?name={upperRun}alpha" as "ga-viewer"
    Then the response status is "200"
    And the list item names are "{Alpha}"
    And the response field "total" is the integer "1"

  @D19 @D168 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: Invalid name filter values get 400
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/vocabularies?name=<value>" as "ga-viewer"
    Then the response status is "400"
    And the problem has one issue with in "query" and name "name"
    Examples:
      | value |
      |       |
      | +     |
      | bad_value |
      | AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA |

  @Q2 @NFR-04 @D19
  Scenario Outline: Minimum and maximum name filter lengths are accepted
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/vocabularies?name=<value>" as "ga-viewer"
    Then the response status is "200"
    Examples:
      | value |
      | A     |
      | AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA |

  @AC_SIMPL-18164_AC1 @D3 @D23
  Scenario: The status filter uses vocabulary status and status sort is alphabetical
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And a vocabulary "B" with description "Version one" and changelog "Initial version."
    And vocabulary "B" has status "DEPRECATED"
    And a vocabulary "C" with description "Version one" and changelog "Initial version."
    When I send "GET" to "/vocabularies?name={run}&status=DEPRECATED" as "ga-viewer"
    Then the list item names are "{B}"
    When I send "GET" to "/vocabularies?name={run}&sort=status" as "ga-viewer"
    Then the list item names are "{A}|{C}|{B}"
    When I send "GET" to "/vocabularies?name={run}&sort=-status" as "ga-viewer"
    Then the list item names are "{B}|{A}|{C}"

  @AC_SIMPL-18164_AC1 @D20 @D58 @D110 @D116
  Scenario: Creation date filters match a UTC day and an exact second
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send "GET" to "/vocabularies?name={run}&creationDate={creationDay:A}" as "ga-viewer"
    Then the response status is "200"
    And the list item names are "{A}"
    When I send "GET" to "/vocabularies?name={run}&creationDate={creation:A}" as "ga-viewer"
    Then the response status is "200"
    And the list item names are "{A}"
    When I send "GET" to "/vocabularies?name={run}&creationDate={creationNaive:A}" as "ga-viewer"
    Then the response status is "200"
    And the list item names are "{A}"

  @AC_SIMPL-18164_AC1 @D20 @D25
  Scenario: The last update filter matches the stored last update date
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send "GET" to "/vocabularies?name={run}&lastUpdated={updatedDay:A}" as "ga-viewer"
    Then the response status is "200"
    And the list item names are "{A}"
    When I send "GET" to "/vocabularies?name={run}&lastUpdated={updated:A}" as "ga-viewer"
    Then the response status is "200"
    And the list item names are "{A}"

  @D20 @D130 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: Invalid calendar dates and excessive offsets get 400
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/vocabularies?<query>" as "ga-viewer"
    Then the response status is "400"
    And the problem has one issue with in "query" and name "<issue>"
    Examples:
      | query                                      | issue        |
      | creationDate=2026-02-30                    | creationDate |
      | lastUpdated=2026-13-01                     | lastUpdated  |
      | creationDate=2026-01-01T00:00:00+19:00     | creationDate |
      | lastUpdated=2026-01-01T00:00:00-19:00      | lastUpdated  |

  @AC_SIMPL-18164_AC2 @D22 @D59
  Scenario: A filter with no matches returns a successful empty page
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/vocabularies?name={run}NoMatch" as "ga-viewer"
    Then the response status is "200"
    And the response items are empty
    And the response field "total" is the integer "0"
    And the response field "totalPages" is the integer "0"
    And the paging link "self" is present
    And the paging link "first" is present
    And the paging link "prev" is absent
    And the paging link "next" is absent
    And the paging link "last" is absent

  @AC_SIMPL-18164_AC3 @D22 @D23 @D59 @D78 @D111
  Scenario: Pagination preserves sorting, filters and complete links
    Given a vocabulary "C" with description "Version one" and changelog "Initial version."
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And a vocabulary "B" with description "Version one" and changelog "Initial version."
    When I send "GET" to "/vocabularies?name={run}&sort=name&page=1&pageSize=2" as "ga-viewer"
    Then the response status is "200"
    And the list item names are "{A}|{B}"
    And the response field "total" is the integer "3"
    And the response field "totalPages" is the integer "2"
    And the paging link "self" is "/vocabularies?page=1&pageSize=2&name={run}&sort=name"
    And the paging link "first" is "/vocabularies?page=1&pageSize=2&name={run}&sort=name"
    And the paging link "next" is "/vocabularies?page=2&pageSize=2&name={run}&sort=name"
    And the paging link "last" is "/vocabularies?page=2&pageSize=2&name={run}&sort=name"
    And every paging link contains page and pageSize
    When I send "GET" to "/vocabularies?name={run}&sort=name&page=2&pageSize=2" as "ga-viewer"
    Then the list item names are "{C}"
    And the paging link "prev" is "/vocabularies?page=1&pageSize=2&name={run}&sort=name"
    When I send "GET" to "/vocabularies?name={run}&sort=name&page=9&pageSize=2" as "ga-viewer"
    Then the response status is "200"
    And the response items are empty
    And the response field "total" is the integer "3"
    And the response field "totalPages" is the integer "2"
    And the paging link "prev" points to page "2"

  @D22 @D59 @D91
  Scenario: The maximum int32 page number returns an empty page with prev on the last page
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send "GET" to "/vocabularies?name={run}&page=2147483647&pageSize=100" as "ga-viewer"
    Then the response status is "200"
    And the response items are empty
    And the response field "total" is the integer "1"
    And the response field "totalPages" is the integer "1"
    And the paging link "prev" points to page "1"

  @D23 @D58
  Scenario: Default name order is ascending by code point
    Given a vocabulary "Ab" with description "Version one" and changelog "Initial version."
    And a vocabulary "AZ" with description "Version one" and changelog "Initial version."
    When I send "GET" to "/vocabularies?name={run}" as "ga-viewer"
    Then the list item names are "{AZ}|{Ab}"

  @AC_SIMPL-18164_AC1 @D23
  Scenario Outline: Creation and last update sorting use their timestamps with name ties
    Given vocabularies "C" and "A" share a creation second and "B" is created later
    And the next UTC second starts
    And vocabulary "C" has status "DEPRECATED"
    When I send "GET" to "/vocabularies?name={run}&sort=<sort>" as "ga-viewer"
    Then the response status is "200"
    And the list item names are "<expected>"
    Examples:
      | sort           | expected      |
      | creationDate   | {A}\|{C}\|{B} |
      | -creationDate  | {B}\|{A}\|{C} |
      | lastUpdated    | {A}\|{B}\|{C} |
      | -lastUpdated   | {C}\|{B}\|{A} |

  @AC_SIMPL-18168_AC1 @D5 @D22 @D23 @D26 @D27
  Scenario: Version history is newest first and every version points to the latest version
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    And vocabulary "A" has a new version with description "Version three" and changelog "Third version."
    When I send "GET" to "/vocabularies/{A}/versions?pageSize=100" as "ga-viewer"
    Then the response status is "200"
    And the version numbers are "3|2|1"
    And the response field "total" is the integer "3"
    And the response field "items.0.name" is "{A}"
    And the response field "items.0.description" is "Version three"
    And the response field "items.0.changelog" is "Third version."
    And the response field "items.0.createdBy" is "ga-admin@example.com"
    And the response field "items.0.latestVersionHref" is "/vocabularies/{A}/versions/3"
    And the response field "items.2.latestVersionHref" is "/vocabularies/{A}/versions/3"

  @D23 @D154 @D196
  Scenario Outline: Version sort ties always use version descending
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    And vocabulary "A" has a new version with description "Version three" and changelog "Third version."
    And version "1" of vocabulary "A" has status "ACTIVE"
    When I send "GET" to "/vocabularies/{A}/versions?pageSize=100&sort=<sort>" as "ga-viewer"
    Then the response status is "200"
    And the version numbers are "<versions>"
    Examples:
      | sort      | versions  |
      | name      | 3\|2\|1     |
      | -name     | 3\|2\|1     |
      | status    | 3\|1\|2     |
      | -status   | 2\|3\|1     |

  @AC_SIMPL-18168_AC2 @D24 @D66 @D48 @negative @BLG-err-problem @API-45
  Scenario: Version history for an unknown vocabulary returns 404
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/vocabularies/{Missing}/versions" as "ga-viewer"
    Then the response status is "404"
    And the problem detail is "Vocabulary with name '{Missing}' was not found."
    And the problem has one issue with in "path" and name "vocabularyName"

  @AC_SIMPL-18166_AC1 @D26 @D27 @D29 @D70 @D116
  Scenario: Full version details include metadata and the exact stored content
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    When I send "GET" to "/vocabularies/{A}/versions/1" as "ga-viewer"
    Then the response status is "200"
    And the response field "name" is "{A}"
    And the response field "version" is the integer "1"
    And the response field "description" is "Version one"
    And the response field "changelog" is "Initial version."
    And the response field "status" is "DEPRECATED"
    And the response field "createdBy" is "ga-admin@example.com"
    And the response field "href" is "/vocabularies/{A}/versions/1"
    And the response field "latestVersionHref" is "/vocabularies/{A}/versions/2"
    And the response field "contentHref" is "{contentBase}/content/{A}/versions/1"
    When I send "GET" to "/content/{A}/versions/1" as "ga-viewer"
    Then the response status is "200"
    And the download content type is exactly "text/turtle"
    And the download filename is "{A}-v1.ttl"
    And the download is the content of version "1" of vocabulary "A"

  @D5 @D29 @D70
  Scenario: Latest and numbered downloads use their own bytes and filenames
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    When I send "GET" to "/content/{A}" as "ga-viewer"
    Then the response status is "200"
    And the download content type is exactly "text/turtle"
    And the download filename is "{A}.ttl"
    And the download is the content of version "2" of vocabulary "A"
    When I send "GET" to "/content/{A}/versions/1" as "ga-viewer"
    Then the response status is "200"
    And the download filename is "{A}-v1.ttl"
    And the download is the content of version "1" of vocabulary "A"

  @D38 @D153 @D184
  Scenario: Internal search keeps request order, removes repeats and omits missing references
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    And a vocabulary "B" with description "Version one" and changelog "Initial version."
    When I send "POST" to "/vocabularies/searches" with this JSON as "ga-viewer"
      """
      {"items":[{"name":"{A}"},{"name":"{A}","version":1},{"name":"{A}"},{"name":"{Missing}"},{"name":"{A}","version":99},{"name":"{B}","version":1}]}
      """
    Then the response status is "200"
    And the search results are "A:2:true:ACTIVE|A:1:false:DEPRECATED|B:1:false:ACTIVE"
    And the response field "page" is the integer "1"
    And the response field "pageSize" is the integer "100"
    And the response field "total" is the integer "3"
    And the response field "totalPages" is the integer "1"
    And the response has no paging links
    And the response field "items.0.href" is "/vocabularies/{A}/versions/2"
    And the response field "items.1.contentHref" is "{contentBase}/content/{A}/versions/1"

  @D3 @D5 @D38
  Scenario: Latest and explicit search results carry different status levels
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    And vocabulary "A" has status "DEPRECATED"
    When I send "POST" to "/vocabularies/searches" with this JSON as "ga-viewer"
      """
      {"items":[{"name":"{A}"},{"name":"{A}","version":2}]}
      """
    Then the response status is "200"
    And the search results are "A:2:true:DEPRECATED|A:2:false:ACTIVE"

  @D38 @D153
  Scenario: An internal search with no matching references has empty paging totals
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/vocabularies/searches" with JSON "{\"items\":[{\"name\":\"{Missing}\"}]}" as "ga-viewer"
    Then the response status is "200"
    And the response items are empty
    And the response field "page" is the integer "1"
    And the response field "pageSize" is the integer "100"
    And the response field "total" is the integer "0"
    And the response field "totalPages" is the integer "0"
    And the response has no paging links

  @Q2 @NFR-04 @D38
  Scenario Outline: Internal search accepts from 1 through 100 items
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send an internal search with "<count>" items
    Then the response status is "200"
    And the result count is "1"
    Examples:
      | count |
      | 1     |
      | 100   |

  @Q2 @NFR-04 @D38 @D205 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: Empty and over-limit internal searches get 400
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send an internal search with "<count>" items
    Then the response status is "400"
    And the problem has one issue with in "body" and name "items"
    Examples:
      | count |
      | 0     |
      | 101   |

  @D68 @D91 @D182 @D203 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: Invalid internal search items name the exact array element
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/vocabularies/searches" with this JSON as "ga-viewer"
      """
      <body>
      """
    Then the response status is "400"
    And the problem has one issue with in "body" and name "<issue>"
    Examples:
      | body                                      | issue             |
      | {"items":[{"name":"lower"}]}             | items[0].name     |
      | {"items":[{"name":"ValidName","version":0}]} | items[0].version |
      | {"items":[{"name":"ValidName","version":1.0}]} | items[0].version |
      | {"items":[{"name":"ValidName","version":1e1}]} | items[0].version |
      | {"items":[{"name":"ValidName","version":2147483648}]} | items[0].version |

  @D38 @D52 @D48 @negative @BLG-err-problem @API-45
  Scenario: Any query parameter on a search gets 400
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/vocabularies/searches?page=1" with JSON "{\"items\":[{\"name\":\"ValidName\"}]}" as "ga-viewer"
    Then the response status is "400"
    And the problem has one issue with in "query" and name "page"

  @D38 @D15 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: A search with the wrong media type gets 415
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/vocabularies/searches" with content type "text/plain" and body "items" as "ga-viewer"
    Then the response status is "415"
    And the problem type is "urn:problem-type:simpl:unsupportedMediaType"

  @D21 @D52 @D138 @D48 @negative @BLG-err-problem @API-45
  Scenario: Unknown and repeated query parameters get one issue per parameter
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/vocabularies?unknown=value" as "ga-viewer"
    Then the response status is "400"
    And the problem has one issue with in "query" and name "unknown"
    When I send "GET" to "/vocabularies?name=One&name=Two" as "ga-viewer"
    Then the response status is "400"
    And the problem has one issue with in "query" and name "name"

  @AC_SIMPL-18164_AC4 @D21 @D48 @negative @BLG-err-problem @API-45
  Scenario: An unsupported sort value gets 400 and no result set
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/vocabularies?sort=description" as "ga-viewer"
    Then the response status is "400"
    And the problem has one issue with in "query" and name "sort"
    And the response has no items field

  @D20 @D168
  Scenario: A plus sign in a valid date-time offset is not treated as a space
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/vocabularies?name={run}&creationDate=2026-01-01T00:00:00+01:00" as "ga-viewer"
    Then the response status is "200"
    And the response field "total" is the integer "0"
    And the response items are empty
