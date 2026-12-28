Feature: Register, search, download and remove external vocabularies

  @D27 @D29 @D30 @D41 @D56 @D66 @D73 @D110 @API-12
  Scenario: Registration returns metadata and supports normalized content lookup and deletion
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/external-vocabularies" with form fields:
      | field       | value                                      |
      | name        | External{run}                              |
      | namespaceUri | https://example.org/ns/{run}/             |
      | aliasUris   | https://example.org/alias-one/{run}/       |
      | aliasUris   | https://example.org/alias-two/{run}/       |
      | description | Registered external vocabulary             |
      | sourceUri   | https://example.org/source/{run}/vocab.ttl |
    Then the response status is 201
    And the response content type is "application/json"
    And the response header "Location" is "/external-vocabularies/External{run}"
    And the response JSON field "href" is "/external-vocabularies/External{run}"
    And the response JSON field "name" is "External{run}"
    And the response JSON field "namespaceUri" is "https://example.org/ns/{run}/"
    And the response JSON field "aliasUris.0" is "https://example.org/alias-one/{run}/"
    And the response JSON field "aliasUris.1" is "https://example.org/alias-two/{run}/"
    And the response JSON field "sourceUri" is "https://example.org/source/{run}/vocab.ttl"
    And the response JSON field "description" is "Registered external vocabulary"
    And the response JSON field "createdBy" is "ga-admin@example.com"
    And the response JSON field "creationDate" has a value matching "[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z"
    When I send "GET" to "/external-vocabularies/External{run}"
    Then the response status is 200
    And the response JSON field "namespaceUri" is "https://example.org/ns/{run}/"
    When I send "GET" to "/external-vocabularies/External{run}/content"
    Then the response status is 200
    And the response content type is "text/turtle"
    And the response header "Content-Disposition" is "attachment; filename=\"External{run}.ttl\""
    And the downloaded content equals the request file
    When I send "POST" to "/external-vocabularies/content" with JSON:
      """
      {"namespaceUri": "https://example.org/alias-one/{run}#"}
      """
    Then the response status is 200
    And the response content type is "text/turtle"
    And the response header "Content-Disposition" is "attachment; filename=\"External{run}.ttl\""
    And the downloaded content equals the request file
    When I send "DELETE" to "/external-vocabularies/External{run}"
    Then the response status is 204
    And the response body is empty
    When I send "GET" to "/external-vocabularies/External{run}"
    Then the response status is 404
    And the response is a problem with type "urn:problem-type:belgif:resourceNotFound"
    And the response problem detail is "External vocabulary with name 'External{run}' was not found."
    And the response has one issue in "path" named "name"
    When I send "GET" to "/external-vocabularies/External{run}/content"
    Then the response status is 404
    And the response is a problem with type "urn:problem-type:belgif:resourceNotFound"
    And the response problem detail is "External vocabulary with name 'External{run}' was not found."
    And the response has one issue in "path" named "name"
    When I send "POST" to "/external-vocabularies/content" with JSON:
      """
      {"namespaceUri": "https://example.org/ns/{run}/"}
      """
    Then the response status is 404
    And the response is a problem with type "urn:problem-type:belgif:resourceNotFound"
    And the response problem detail is "External vocabulary with namespaceUri 'https://example.org/ns/{run}/' was not found."
    And the response has one issue in "body" named "namespaceUri"

  @D56 @D110 @D148
  Scenario: Alias list is always present and a blank optional description has no value
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/external-vocabularies" with form fields:
      | field       | value                          |
      | name        | External{run}                  |
      | namespaceUri | https://example.org/ns/{run}/ |
      | description |                                |
    Then the response status is 201
    And the response JSON field "aliasUris" contains an empty array
    And the response JSON field "description" has no value

  @D9 @D30 @D41 @negative @BLG-err-problem
  Scenario: External registration checks Turtle syntax and stores nothing on failure
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/invalid.ttl"
    When I send "POST" to "/external-vocabularies" with form fields:
      | field       | value                          |
      | name        | External{run}                  |
      | namespaceUri | https://example.org/ns/{run}/ |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has 1 issues
    And the response has one issue in "body" named "vocabularyFile"
    And the issue named "vocabularyFile" has detail containing "Encountered invalid Turtle syntax"
    And the response JSON field "validationWarnings" has no value
    When I send "POST" to "/external-vocabulary/searches" with JSON:
      """
      {"namespaceUri": "https://example.org/ns/{run}/"}
      """
    Then the response status is 200
    And the response JSON field "total" is 0

  @D9 @D30 @D41
  Scenario: External registration does not run semantic validation or emit warnings
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "semantic error only" .
      """
    When I send "POST" to "/external-vocabularies" with form fields:
      | field       | value                          |
      | name        | External{run}                  |
      | namespaceUri | https://example.org/ns/{run}/ |
    Then the response status is 201
    And the response JSON field "validationWarnings" has no value
    And the response JSON field "issues" has no value

  @D9 @D70 @negative @BLG-err-problem
  Scenario: Empty external content is rejected with S6
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      """
    When I send "POST" to "/external-vocabularies" with form fields:
      | field       | value                          |
      | name        | External{run}                  |
      | namespaceUri | https://example.org/ns/{run}/ |
    Then the response status is 400
    And the response has 1 issues
    And the issue named "vocabularyFile" has detail "Vocabulary contains no statements"
    And the issue named "vocabularyFile" has location "document"

  @D30 @D51 @D55 @D56 @D147 @negative @BLG-err-problem
  Scenario: External conflicts stop at name, then namespace, then aliases in request order
    Given I am authenticated as "ga-admin"
    And an external vocabulary "External{run}" has namespace "https://example.org/ns/{run}/" and aliases "https://example.org/alias/{run}/,https://example.org/second-alias/{run}/"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/external-vocabularies" with form fields:
      | field       | value                               |
      | name        | external{run}                       |
      | namespaceUri | https://example.org/ns/{run}/      |
      | aliasUris   | https://example.org/alias/{run}/    |
    Then the response status is 400
    And the response has an issue in "body" named "name"
    When I send "POST" to "/external-vocabularies" with form fields:
      | field       | value                               |
      | name        | EXTERNAL{run}                       |
      | namespaceUri | https://example.org/ns/{run}/      |
      | aliasUris   | https://example.org/alias/{run}/    |
    Then the response status is 409
    And the response is a problem with type "urn:problem-type:simpl:conflict"
    And the response problem detail is "An external vocabulary with name 'EXTERNAL{run}' is already registered."
    When I send "POST" to "/external-vocabularies" with form fields:
      | field       | value                               |
      | name        | Other{run}                          |
      | namespaceUri | https://example.org/ns/{run}       |
      | aliasUris   | https://example.org/alias/{run}/    |
    Then the response status is 409
    And the response problem detail is "An external vocabulary with namespace or alias 'https://example.org/ns/{run}' is already registered."
    When I send "POST" to "/external-vocabularies" with form fields:
      | field       | value                               |
      | name        | Other{run}                          |
      | namespaceUri | https://example.org/other/{run}/   |
      | aliasUris   | https://example.org/alias/{run}#    |
    Then the response status is 409
    And the response problem detail is "An external vocabulary with namespace or alias 'https://example.org/alias/{run}#' is already registered."
    When I send "POST" to "/external-vocabularies" with form fields:
      | field        | value                               |
      | name         | Other{run}                          |
      | namespaceUri | https://example.org/other-two/{run}/ |
      | aliasUris    | https://example.org/second-alias/{run}/ |
      | aliasUris    | https://example.org/alias/{run}/    |
    Then the response status is 409
    And the response problem detail is "An external vocabulary with namespace or alias 'https://example.org/second-alias/{run}/' is already registered."
    When I send "POST" to "/external-vocabulary/searches" with JSON:
      """
      {"namespaceUri": "https://example.org/other/{run}/"}
      """
    Then the response status is 200
    And the response JSON field "total" is 0

  @D56 @D73 @negative @BLG-err-problem
  Scenario: A relative external namespace URI is rejected
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/external-vocabularies" with form fields:
      | field        | value         |
      | name         | External{run} |
      | namespaceUri | relative/uri  |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "namespaceUri"

  @D56 @D70 @D73 @negative @BLG-err-problem
  Scenario Outline: Invalid external URIs are rejected
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/external-vocabularies" with form fields:
      | field       | value                          |
      | name        | External{run}                  |
      | namespaceUri | https://example.org/ns/{run}/ |
      | <field>     | <value>                        |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "<issue>"

    Examples:
      | field        | value                               | issue        |
      | aliasUris    | relative/uri                        | aliasUris    |
      | aliasUris    | https://example.org/ns/{run}#       | aliasUris    |
      | aliasUris    | a,b                                 | aliasUris    |
      | sourceUri    | relative/uri                        | sourceUri    |

  @D56 @D73 @negative @BLG-err-problem
  Scenario: An alias repeated after normalization is rejected
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/external-vocabularies" with form fields:
      | field        | value                               |
      | name         | External{run}                       |
      | namespaceUri | https://example.org/ns/{run}/       |
      | aliasUris    | https://example.org/alias/{run}/    |
      | aliasUris    | https://example.org/alias/{run}#    |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "aliasUris"

  @D56 @D73 @Q2 @NFR-04
  Scenario: Twenty aliases are accepted and returned in request order
    Given I am authenticated as "ga-admin"
    When I register "External{run}" with namespace "https://example.org/ns/{run}/" and 20 aliases
    Then the response status is 201
    And the response JSON field "aliasUris" has 20 entries
    And the response JSON field "aliasUris" is "{aliases20}"

  @D56 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario: Twenty-one aliases are rejected and no external vocabulary is stored
    Given I am authenticated as "ga-admin"
    When I register "External{run}" with namespace "https://example.org/ns/{run}/" and 21 aliases
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "aliasUris"
    When I send "POST" to "/external-vocabulary/searches" with JSON:
      """
      {"namespaceUri": "https://example.org/ns/{run}/"}
      """
    Then the response status is 200
    And the response JSON field "total" is 0

  @D56 @Q2 @NFR-04
  Scenario: An external description of 1000 characters is accepted
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/external-vocabularies" with form fields:
      | field       | value                          |
      | name        | External{run}                  |
      | namespaceUri | https://example.org/ns/{run}/ |
      | description | {text1000}                     |
    Then the response status is 201
    And the response JSON field "description" is "{text1000}"

  @D56 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario: An external description over 1000 characters is rejected
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/external-vocabularies" with form fields:
      | field       | value                          |
      | name        | External{run}                  |
      | namespaceUri | https://example.org/ns/{run}/ |
      | description | {text1001}                     |
    Then the response status is 400
    And the response has one issue in "body" named "description"

  @D22 @D41 @D78 @D111
  Scenario: External list is paged in name order and rejects unsupported parameters
    Given I am authenticated as "ga-viewer"
    And an external vocabulary "Zulu{run}" exists with namespace "https://example.org/zulu/{run}/"
    And an external vocabulary "Alpha{run}" exists with namespace "https://example.org/alpha/{run}/"
    And an external vocabulary "Middle{run}" exists with namespace "https://example.org/middle/{run}/"
    When I send "GET" to "/external-vocabularies?pageSize=100"
    Then the response status is 200
    And the response page totals are consistent
    And every paging link contains page and pageSize
    And all external vocabulary pages are sorted by name
    When I send "GET" to "/external-vocabularies?sort=name"
    Then the response status is 400
    And the response has one issue in "query" named "sort"
    When I send "GET" to "/external-vocabularies?name=External{run}"
    Then the response status is 400
    And the response has one issue in "query" named "name"

  @D41 @D49 @D54 @D66 @D204 @negative @BLG-err-problem
  Scenario: External paths distinguish invalid, unknown and case-mismatched names
    Given I am authenticated as "ga-admin"
    And an external vocabulary "External{run}" exists with namespace "https://example.org/ns/{run}/"
    When I send "GET" to "/external-vocabularies/lower"
    Then the response status is 400
    And the response has one issue in "path" named "name"
    And the issue named "name" has type "urn:problem-type:belgif:input-validation:schemaViolation" and is in "path"
    When I send "GET" to "/external-vocabularies/EXTERNAL{run}"
    Then the response status is 404
    And the response is a problem with type "urn:problem-type:belgif:resourceNotFound"
    And the response problem detail is "External vocabulary with name 'EXTERNAL{run}' was not found."
    And the response has one issue in "path" named "name"
    When I send "DELETE" to "/external-vocabularies/Missing{run}"
    Then the response status is 404
    And the response is a problem with type "urn:problem-type:belgif:resourceNotFound"
    And the response problem detail is "External vocabulary with name 'Missing{run}' was not found."
    And the response has one issue in "path" named "name"

  @D38 @D153
  Scenario: External search normalizes URIs, preserves first-match order and removes duplicates
    Given I am authenticated as "ga-viewer"
    And an external vocabulary "Alpha{run}" has namespace "https://example.org/a/{run}/" and aliases "https://example.org/a-alias/{run}/,https://example.org/a-second/{run}/"
    And an external vocabulary "Beta{run}" exists with namespace "https://example.org/b/{run}/"
    And an external vocabulary "AliasA{run}" has namespace "https://example.org/alias-a-ns/{run}/" and aliases "https://example.org/alias-a/{run}/"
    And an external vocabulary "AliasB{run}" has namespace "https://example.org/alias-b-ns/{run}/" and aliases "https://example.org/alias-b/{run}/"
    When I send "POST" to "/external-vocabulary/searches" with JSON:
      """
      {
        "namespaceUris": ["https://example.org/missing/{run}/", "https://example.org/a/{run}", "https://example.org/b/{run}/"],
        "aliasUris": ["https://example.org/a-alias/{run}#", "https://example.org/a-second/{run}/"]
      }
      """
    Then the response status is 200
    And the response items are named "Alpha{run},Beta{run}"
    And the response JSON field "page" is 1
    And the response JSON field "pageSize" is 100
    And the response JSON field "total" is 2
    And the response JSON field "totalPages" is 1
    And the response has no paging links
    And the response JSON field "items.0.aliasUris.0" is "https://example.org/a-alias/{run}/"
    When I send "POST" to "/external-vocabulary/searches" with JSON:
      """
      {"aliasUri": "https://example.org/a-second/{run}#"}
      """
    Then the response status is 200
    And the response items are named "Alpha{run}"
    When I send "POST" to "/external-vocabulary/searches" with JSON:
      """
      {
        "namespaceUris": ["https://example.org/b/{run}/"],
        "aliasUris": ["https://example.org/alias-b/{run}/", "https://example.org/alias-a/{run}/"]
      }
      """
    Then the response status is 200
    And the response items are named "Beta{run},AliasB{run},AliasA{run}"
    And the response JSON field "total" is 3

  @D38 @D68 @negative @BLG-err-problem
  Scenario Outline: External search enforces exactly one request branch
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/external-vocabulary/searches" with JSON:
      """
      <payload>
      """
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "<issue>"

    Examples:
      | payload            | issue |
      | {}                 | body  |
      | {"namespaceUri": "https://example.org/a", "aliasUri": "https://example.org/b"} | body |
      | {"namespaceUri": "https://example.org/a", "namespaceUris": ["https://example.org/b"]} | body |

  @D38 @D137 @D182 @negative @BLG-err-problem
  Scenario Outline: External search names empty arrays and bad elements precisely
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/external-vocabulary/searches" with JSON:
      """
      <payload>
      """
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "<issue>"

    Examples:
      | payload              | issue          |
      | {"namespaceUris": []} | namespaceUris |
      | {"aliasUris": []}     | aliasUris     |
      | {"namespaceUris": ["relative/uri"]} | namespaceUris[0] |
      | {"aliasUris": ["https://example.org/ok", "relative/uri"]} | aliasUris[1] |

  @D38 @Q2 @NFR-04
  Scenario: One hundred external URIs in total are accepted
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/external-vocabulary/searches" with JSON:
      """
      {externalBoth100}
      """
    Then the response status is 200
    And the response JSON field "total" is 0
    And the response JSON field "totalPages" is 0
    When I send "POST" to "/external-vocabulary/searches" with JSON:
      """
      {external100}
      """
    Then the response status is 200

  @D38 @D68 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario Outline: More than 100 external URIs are rejected with the decided issue name
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/external-vocabulary/searches" with JSON:
      """
      <payload>
      """
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "<issue>"

    Examples:
      | payload            | issue         |
      | {external101}      | namespaceUris |
      | {externalBoth101}  | aliasUris     |

  @D66 @D73 @negative @BLG-err-problem
  Scenario: External content lookup reports an unknown URI exactly as sent
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/external-vocabularies/content" with JSON:
      """
      {"namespaceUri": "https://example.org/missing/{run}#"}
      """
    Then the response status is 404
    And the response is a problem with type "urn:problem-type:belgif:resourceNotFound"
    And the response problem detail is "External vocabulary with namespaceUri 'https://example.org/missing/{run}#' was not found."
    And the response has one issue in "body" named "namespaceUri"
    When I send "POST" to "/external-vocabularies/content" with JSON:
      """
      {"namespaceUri": "relative/uri"}
      """
    Then the response status is 400
    And the response has one issue in "body" named "namespaceUri"

  @D12 @D42
  Scenario: Registration order changes only the warning on later internal creations
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix outside: <https://example.org/shared/{run}/> .
      ex:s ex:related outside:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | Before registration |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response has validation warning with code "externalReferenceSkipped"
    When I send "POST" to "/external-vocabularies" with form fields:
      | field       | value                          |
      | name        | External{run}                  |
      | namespaceUri | https://example.org/shared/{run}/ |
    Then the response status is 201
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value       |
      | description | After registration |
      | changelog   | Registered. |
    Then the response status is 201
    And the response has no validation warnings

  @D41 @D42
  Scenario: Removing a referenced external vocabulary leaves internal content and status untouched
    Given I am authenticated as "ga-admin"
    And an external vocabulary "External{run}" exists with namespace "https://example.org/shared/{run}/"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix outside: <https://example.org/shared/{run}/> .
      ex:s ex:related outside:Thing .
      """
    And a vocabulary "Vocab{run}" exists from the request file with description "Internal reference"
    When I send "DELETE" to "/external-vocabularies/External{run}"
    Then the response status is 204
    When I read version 1 of "Vocab{run}"
    Then the response status is 200
    And the response JSON field "status" is "ACTIVE"
    When I download version 1 of "Vocab{run}"
    Then the response status is 200
    And the downloaded content equals the request file
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Later{run}  |
      | description | After removal |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response has validation warning with code "externalReferenceSkipped"

  @D30 @D42
  Scenario: Internal and external vocabularies may share a name independently
    Given I am authenticated as "ga-admin"
    And a vocabulary "Shared{run}" exists
    And an external vocabulary "Shared{run}" exists with namespace "https://example.org/shared/{run}/"
    When I send "DELETE" to "/external-vocabularies/Shared{run}"
    Then the response status is 204
    When I read vocabulary "Shared{run}"
    Then the response status is 200
    And the response JSON field "name" is "Shared{run}"
