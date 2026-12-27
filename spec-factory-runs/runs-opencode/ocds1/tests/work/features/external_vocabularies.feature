Feature: External vocabulary registration, lookup, content and deletion

  @AC_SIMPL-18196_AC1 @D27 @D30 @D41 @D56 @D73 @D110
  Scenario: Registration returns metadata and preserves namespace and alias strings
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value                                      |
      | name          | {E}                                        |
      | namespaceUri  | https://example.com/{run}/external/main#  |
      | aliasUris     | https://example.com/{run}/external/one#   |
      | aliasUris     | https://example.com/{run}/external/two/   |
      | sourceUri     | https://example.com/{run}/external/source |
      | description   | Registered external vocabulary            |
      | vocabularyFile | fixture:valid.ttl                          |
    Then the response status is "201"
    And the response field "href" is "/external-vocabularies/{E}"
    And the response field "name" is "{E}"
    And the response field "namespaceUri" is "https://example.com/{run}/external/main#"
    And the response field "aliasUris" is the list "https://example.com/{run}/external/one#|https://example.com/{run}/external/two/"
    And the response field "sourceUri" is "https://example.com/{run}/external/source"
    And the response field "description" is "Registered external vocabulary"
    And the response field "createdBy" is "ga-admin@example.com"
    And the response field "creationDate" is a UTC timestamp
    And the response header "Location" is "/external-vocabularies/{E}"
    When I send "GET" to "/external-vocabularies/{E}/content" as "ga-viewer"
    Then the response status is "200"
    And the download is the last uploaded vocabulary content

  @D30 @D41
  Scenario: Registration checks Turtle syntax but not semantic rules
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {E}               |
      | namespaceUri  | https://example.com/{run}/semantic# |
      | vocabularyFile | @prefix ex: <https://example.com/{run}/semantic#> . @prefix owl: <http://www.w3.org/2002/07/owl#> . ex:p a owl:ObjectProperty . ex:s ex:p "literal" . |
    Then the response status is "201"
    And the response does not contain the field "validationWarnings"

  @D9 @D41 @D48 @D65 @negative @BLG-err-problem @API-45
  Scenario: Invalid external Turtle gets one syntax issue and is not registered
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {E}               |
      | namespaceUri  | https://example.com/{run}/invalid# |
      | vocabularyFile | fixture:invalid.ttl |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "vocabularyFile"
    And the issue detail starts with "Encountered invalid Turtle syntax"
    When I send "GET" to "/external-vocabularies/{E}" as "ga-viewer"
    Then the response status is "404"

  @D30 @D41 @D70 @D48 @negative @BLG-err-problem @API-45
  Scenario: An empty external file is rejected with S6
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {E}               |
      | namespaceUri  | https://example.com/{run}/empty# |
      | vocabularyFile | empty             |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "vocabularyFile"
    And the issue detail is "Vocabulary contains no statements"
    And the issue location is "document"

  @D30 @D56 @D147 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: External name conflict is checked before namespace and alias conflicts
    Given an external vocabulary "E" with namespace "https://example.com/{run}/original#" and aliases "https://example.com/{run}/existing-alias#"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {E}               |
      | namespaceUri  | https://example.com/{run}/original# |
      | aliasUris     | https://example.com/{run}/existing-alias# |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "409"
    And the problem type is "urn:problem-type:simpl:conflict"
    And the problem detail is "An external vocabulary with name '{E}' is already registered."

  @D30 @D56 @D147 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: External names are unique case-insensitively
    Given an external vocabulary "E" with namespace "https://example.com/{run}/original#"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {upper:E}         |
      | namespaceUri  | https://example.com/{run}/different# |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "409"
    And the problem type is "urn:problem-type:simpl:conflict"

  @D30 @D55 @D66 @D147 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Namespace uniqueness ignores one trailing hash or slash
    Given an external vocabulary "E" with namespace "https://example.com/{run}/namespace#"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {F}               |
      | namespaceUri  | https://example.com/{run}/namespace |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "409"
    And the problem detail is "An external vocabulary with namespace or alias 'https://example.com/{run}/namespace' is already registered."

  @D30 @D147 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Alias conflicts are reported in request order using the URI as sent
    Given an external vocabulary "E" with namespace "https://example.com/{run}/main#" and aliases "https://example.com/{run}/alias-one#|https://example.com/{run}/alias-two#"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {F}               |
      | namespaceUri  | https://example.com/{run}/new-main# |
      | aliasUris     | https://example.com/{run}/alias-two |
      | aliasUris     | https://example.com/{run}/alias-one# |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "409"
    And the problem detail is "An external vocabulary with namespace or alias 'https://example.com/{run}/alias-two' is already registered."

  @D37 @D56 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: External registration enforces name length and pattern rules
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | <name>            |
      | namespaceUri  | https://example.com/{run}/name-rules# |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "name"
    Examples:
      | name                                                                 |
      | lowerCase                                                            |
      | Ab                                                                   |
      | AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA |
      | Invalid_Name                                                         |

  @D30 @D56
  Scenario: Internal and external vocabularies may share a name
    Given a vocabulary "A" with description "Internal" and changelog "Initial version."
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {A}               |
      | namespaceUri  | https://example.com/{run}/shared# |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "201"
    And the response field "name" is "{A}"

  @D73 @D48 @negative @BLG-err-problem @API-45
  Scenario: A relative registration namespace URI gets 400
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {E}               |
      | namespaceUri  | relative/uri      |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "namespaceUri"

  @D73 @D48 @negative @BLG-err-problem @API-45
  Scenario: A relative registration alias URI gets 400
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {E}               |
      | namespaceUri  | https://example.com/{run}/valid# |
      | aliasUris     | relative/uri      |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "aliasUris"

  @D73 @D48 @negative @BLG-err-problem @API-45
  Scenario: A relative registration source URI gets 400
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {E}               |
      | namespaceUri  | https://example.com/{run}/valid# |
      | sourceUri     | relative/uri      |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "sourceUri"

  @D56 @D73 @D48 @negative @BLG-err-problem @API-45
  Scenario: An alias duplicating the namespace after normalization gets 400
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {E}               |
      | namespaceUri  | https://example.com/{run}/duplicate# |
      | aliasUris     | https://example.com/{run}/duplicate |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "aliasUris"

  @D56 @D73 @D48 @negative @BLG-err-problem @API-45
  Scenario: Repeated aliases after normalization get 400
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {E}               |
      | namespaceUri  | https://example.com/{run}/main# |
      | aliasUris     | https://example.com/{run}/alias# |
      | aliasUris     | https://example.com/{run}/alias/ |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "aliasUris"

  @D70 @D73 @D48 @negative @BLG-err-problem @API-45
  Scenario: Commas in an alias part are not split into separate URIs
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {E}               |
      | namespaceUri  | https://example.com/{run}/main# |
      | aliasUris     | a,b               |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "aliasUris"

  @Q2 @NFR-04 @D56
  Scenario: Twenty aliases are accepted in request order
    Given I am authenticated as "ga-admin"
    When I register external vocabulary "E" with "20" aliases
    Then the response status is "201"
    And the response field "aliasUris" has "20" entries
    And the external aliases for "E" are returned in request order

  @Q2 @NFR-04 @D56 @D48 @negative @BLG-err-problem @API-45
  Scenario: Twenty-one aliases get 400
    Given I am authenticated as "ga-admin"
    When I register external vocabulary "E" with "21" aliases
    Then the response status is "400"
    And the problem has one issue with in "body" and name "aliasUris"

  @D56 @D148
  Scenario: A blank optional external description is absent
    Given I am authenticated as "ga-admin"
    When I register external vocabulary "E" with a whitespace-only description
    Then the response status is "201"
    And the response does not contain the field "description"
    And the response field "aliasUris" is an empty array
    When I send "GET" to "/external-vocabularies/{E}" as "ga-viewer"
    Then the response status is "200"
    And the response does not contain the field "description"

  @Q2 @NFR-04 @D56
  Scenario: An external description at 1000 characters is accepted
    Given I am authenticated as "ga-admin"
    When I register external vocabulary "E" with a description of length "1000"
    Then the response status is "201"
    And the response field "description" has "1000" characters

  @Q2 @NFR-04 @D56 @D48 @negative @BLG-err-problem @API-45
  Scenario: An external description above 1000 characters gets 400
    Given I am authenticated as "ga-admin"
    When I register external vocabulary "E" with a description of length "1001"
    Then the response status is "400"
    And the problem has one issue with in "body" and name "description"

  @Q2 @NFR-04 @D56
  Scenario: A padded external description at 1000 trimmed characters is accepted
    Given I am authenticated as "ga-admin"
    When I register external vocabulary "E" with a padded description of length "1000"
    Then the response status is "201"

  @D41 @D22 @D23 @D58 @D111
  Scenario: External lists are paged in name order with complete links
    Given an external vocabulary "B" with namespace "https://example.com/{run}/list-b#"
    And an external vocabulary "A" with namespace "https://example.com/{run}/list-a#"
    When I send "GET" to "/external-vocabularies?page=1&pageSize=100" as "ga-viewer"
    Then the response status is "200"
    And every paging link contains page and pageSize
    And the external vocabulary list is sorted by name
    And the external list contains vocabulary "A"
    And the external list contains vocabulary "B"

  @D22 @D59
  Scenario: An external page beyond the last is empty and prev points to the last page
    Given an external vocabulary "E" with namespace "https://example.com/{run}/beyond#"
    When I request the page beyond the last external vocabulary page
    Then the external beyond-last page is empty and keeps the total

  @D21 @D41 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: External lists reject filters and sort parameters
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/external-vocabularies?<query>" as "ga-viewer"
    Then the response status is "400"
    And the problem has one issue with in "query" and name "<issue>"
    Examples:
      | query      | issue |
      | sort=name  | sort  |
      | name=Abc   | name  |

  @D41 @D66 @D204 @D48 @negative @BLG-err-problem @API-45
  Scenario: An unknown external name returns the external 404 problem
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/external-vocabularies/{Missing}" as "ga-viewer"
    Then the response status is "404"
    And the problem type is "urn:problem-type:belgif:resourceNotFound"
    And the problem detail is "External vocabulary with name '{Missing}' was not found."
    And the problem has one issue with in "path" and name "name"

  @D49 @D48 @negative @BLG-err-problem @API-45
  Scenario: An invalid external path name gets 400
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/external-vocabularies/lowerCase" as "ga-viewer"
    Then the response status is "400"
    And the problem has one issue with in "path" and name "name"

  @D54 @D48 @negative @BLG-err-problem @API-45
  Scenario: External paths also match name case exactly
    Given an external vocabulary "E" with namespace "https://example.com/{run}/case#"
    When I send "GET" to "/external-vocabularies/{upper:E}" as "ga-viewer"
    Then the response status is "404"

  @D29 @D41 @D70
  Scenario: External content by name returns the exact bytes and filename
    Given an external vocabulary "E" with namespace "https://example.com/{run}/content#"
    When I send "GET" to "/external-vocabularies/{E}/content" as "ga-viewer"
    Then the response status is "200"
    And the download content type is exactly "text/turtle"
    And the download filename is "{E}.ttl"
    And the download is the content of external vocabulary "E"

  @D16 @D30 @D41 @D66 @D73
  Scenario: A viewer can download external content through a normalized alias
    Given an external vocabulary "E" with namespace "https://example.com/{run}/canonical#" and aliases "https://example.com/{run}/alias#"
    When I send "POST" to "/external-vocabularies/content" with JSON "{\"namespaceUri\":\"https://example.com/{run}/alias\"}" as "ga-viewer"
    Then the response status is "200"
    And the download content type is exactly "text/turtle"
    And the download filename is "{E}.ttl"
    And the download is the content of external vocabulary "E"

  @D66 @D48 @negative @BLG-err-problem @API-45
  Scenario: Unknown external content namespace uses the URI as sent in the 404 text
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/external-vocabularies/content" with JSON "{\"namespaceUri\":\"https://example.com/{run}/missing#\"}" as "ga-viewer"
    Then the response status is "404"
    And the problem detail is "External vocabulary with namespaceUri 'https://example.com/{run}/missing#' was not found."
    And the problem has one issue with in "body" and name "namespaceUri"

  @D73 @D48 @negative @BLG-err-problem @API-45
  Scenario: External content lookup rejects a relative namespace URI
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/external-vocabularies/content" with JSON "{\"namespaceUri\":\"relative/uri\"}" as "ga-viewer"
    Then the response status is "400"
    And the problem has one issue with in "body" and name "namespaceUri"

  @AC_SIMPL-18196_AC1 @D41 @D42
  Scenario: Deleting an external vocabulary removes metadata and content but not internal vocabularies
    Given a vocabulary "A" with description "Internal" and changelog "Initial version."
    And an external vocabulary "E" with namespace "https://example.com/{run}/delete#"
    When I send "DELETE" to "/external-vocabularies/{E}" as "ga-admin"
    Then the response status is "204"
    When I send "GET" to "/external-vocabularies/{E}" as "ga-viewer"
    Then the response status is "404"
    When I send "GET" to "/external-vocabularies/{E}/content" as "ga-viewer"
    Then the response status is "404"
    When I send "GET" to "/vocabularies/{A}" as "ga-viewer"
    Then the response status is "200"

  @D41 @D66 @D48 @negative @BLG-err-problem @API-45
  Scenario: Deleting an unknown external vocabulary returns 404
    Given I am authenticated as "ga-admin"
    When I send "DELETE" to "/external-vocabularies/{Missing}" as "ga-admin"
    Then the response status is "404"
    And the problem detail is "External vocabulary with name '{Missing}' was not found."
    And the problem has one issue with in "path" and name "name"

  @D38 @D73 @D153
  Scenario: External batch search normalizes URIs, deduplicates results and keeps request order
    Given an external vocabulary "E1" with namespace "https://example.com/{run}/search-one#" and aliases "https://example.com/{run}/alias-one#"
    And an external vocabulary "E2" with namespace "https://example.com/{run}/search-two#" and aliases "https://example.com/{run}/alias-two#"
    When I send "POST" to "/external-vocabulary/searches" with this JSON as "ga-viewer"
      """
      {"namespaceUris":["https://example.com/{run}/search-two","https://example.com/{run}/missing","https://example.com/{run}/search-one#"],"aliasUris":["https://example.com/{run}/alias-one#","https://example.com/{run}/alias-two/"]}
      """
    Then the response status is "200"
    And the list item names are "{E2}|{E1}"
    And the response field "page" is the integer "1"
    And the response field "pageSize" is the integer "100"
    And the response field "total" is the integer "2"
    And the response field "totalPages" is the integer "1"
    And the response has no paging links

  @D38 @D153
  Scenario: External search with no match returns empty totals and no links
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/external-vocabulary/searches" with JSON "{\"namespaceUri\":\"https://example.com/{run}/no-match\"}" as "ga-viewer"
    Then the response status is "200"
    And the response items are empty
    And the response field "page" is the integer "1"
    And the response field "pageSize" is the integer "100"
    And the response field "total" is the integer "0"
    And the response field "totalPages" is the integer "0"
    And the response has no paging links

  @D38 @D68 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: External search bodies must match exactly one oneOf branch
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/external-vocabulary/searches" with this JSON as "ga-viewer"
      """
      <body>
      """
    Then the response status is "400"
    And the problem has one issue with in "body" and name "body"
    Examples:
      | body |
      | {} |
      | {"namespaceUri":"https://example.com/a","aliasUri":"https://example.com/b"} |
      | {"namespaceUri":"https://example.com/a","namespaceUris":["https://example.com/b"]} |

  @Q2 @NFR-04 @D38
  Scenario Outline: External search accepts at most 100 URIs in total
    Given I am authenticated as "ga-viewer"
    When I send an external search with "<namespaces>" namespace URIs and "<aliases>" alias URIs
    Then the response status is "200"
    And the result count is "0"
    Examples:
      | namespaces | aliases |
      | 1          | 0       |
      | 100        | 0       |
      | 50         | 50      |

  @Q2 @NFR-04 @D38 @D68 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: External search rejects more than 100 URIs with the decided issue name
    Given I am authenticated as "ga-viewer"
    When I send an external search with "<namespaces>" namespace URIs and "<aliases>" alias URIs
    Then the response status is "400"
    And the problem has one issue with in "body" and name "<issue>"
    Examples:
      | namespaces | aliases | issue         |
      | 101        | 0       | namespaceUris |
      | 100        | 1       | aliasUris     |
      | 0          | 101     | aliasUris     |

  @D137 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: Empty external search arrays name the array
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/external-vocabulary/searches" with this JSON as "ga-viewer"
      """
      <body>
      """
    Then the response status is "400"
    And the problem has one issue with in "body" and name "<issue>"
    Examples:
      | body                         | issue         |
      | {"namespaceUris":[]}         | namespaceUris |
      | {"aliasUris":[]}             | aliasUris     |

  @D110 @D182 @D73 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: A bad external search array element names its index
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/external-vocabulary/searches" with this JSON as "ga-viewer"
      """
      <body>
      """
    Then the response status is "400"
    And the problem has one issue with in "body" and name "<issue>"
    Examples:
      | body                                                            | issue             |
      | {"namespaceUris":["https://example.com/valid","relative"]}     | namespaceUris[1]  |
      | {"aliasUris":["relative"]}                                     | aliasUris[0]      |

  @Q2 @NFR-04 @D110 @D150
  Scenario: A JSON search body at exactly 1 MB is accepted
    Given I am authenticated as "ga-viewer"
    When I send an external search JSON body of "1048576" bytes as "ga-viewer"
    Then the response status is "200"
    And the result count is "0"

  @Q2 @NFR-04 @D110 @D150 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: A JSON search body above 1 MB gets 413 without issues
    Given I am authenticated as "ga-viewer"
    When I send an external search JSON body of "1048577" bytes as "ga-viewer"
    Then the response status is "413"
    And the problem type is "urn:problem-type:simpl:payloadTooLarge"
    And the problem detail is "The request body is larger than 1 MB."
    And the problem has no issues

  @D52 @D48 @negative @BLG-err-problem @API-45
  Scenario: External search rejects a query parameter
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/external-vocabulary/searches?page=1" with JSON "{\"namespaceUri\":\"https://example.com/{run}/valid\"}" as "ga-viewer"
    Then the response status is "400"
    And the problem has one issue with in "query" and name "page"

  @D15 @D41 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: External registration rejects a non-multipart request
    Given I am authenticated as "ga-admin"
    When I send "POST" to "/external-vocabularies" with content type "application/json" and body "{}" as "ga-admin"
    Then the response status is "415"
    And the problem type is "urn:problem-type:simpl:unsupportedMediaType"

  @Q2 @NFR-04 @D15 @D41 @D169
  Scenario: External registration accepts a file at exactly 5 MB
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {E}               |
      | namespaceUri  | https://example.com/{run}/exact-large# |
      | vocabularyFile | turtle:5242880    |
    Then the response status is "201"
    When I send "GET" to "/external-vocabularies/{E}/content" as "ga-viewer"
    Then the response status is "200"
    And the download is the last uploaded vocabulary content

  @Q2 @NFR-04 @D15 @D41 @D169 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: External registration enforces the 5 MB file limit
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/external-vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {E}               |
      | namespaceUri  | https://example.com/{run}/large# |
      | vocabularyFile | turtle:5242881    |
    Then the response status is "413"
    And the problem type is "urn:problem-type:simpl:payloadTooLarge"
    And the problem has one issue with in "body" and name "vocabularyFile"
    When I send "GET" to "/external-vocabularies/{E}" as "ga-viewer"
    Then the response status is "404"

  @D12 @D41 @D42
  Scenario: External registration and removal change only later reference warnings
    Given I am authenticated as "ga-admin"
    When I create vocabulary "Source" with description "Version one" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ext: <https://example.com/{run}/lifecycle#> .
      ex:s ex:p ex:o .
      """
    Then the response status is "201"
    And the response has a validation warning with code "externalReferenceSkipped" and location "prefix 'ext' -> 'https://example.com/{run}/lifecycle#'"
    Given an external vocabulary "E" with namespace "https://example.com/{run}/lifecycle#"
    When I create a new version of vocabulary "Source" with description "Version two" and changelog "Registered." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ext: <https://example.com/{run}/lifecycle#> .
      ex:s ex:p ex:o .
      """
    Then the response status is "201"
    And the response field "validationWarnings" is an empty array
    When I send "DELETE" to "/external-vocabularies/{E}" as "ga-admin"
    Then the response status is "204"
    And version "2" of vocabulary "Source" has status "ACTIVE"
    When I send "GET" to "/content/{Source}/versions/2" as "ga-viewer"
    Then the response status is "200"
    And the download is the content of version "2" of vocabulary "Source"
    When I create a new version of vocabulary "Source" with description "Version three" and changelog "Removed." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ext: <https://example.com/{run}/lifecycle#> .
      ex:s ex:p ex:o .
      """
    Then the response status is "201"
    And the response has a validation warning with code "externalReferenceSkipped" and location "prefix 'ext' -> 'https://example.com/{run}/lifecycle#'"
