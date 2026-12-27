Feature: External vocabulary registration and lookup

  @D30 @D41 @D56 @D73 @D110 @AC_SIMPL-18196_AC1
  Scenario: Registering an external vocabulary returns its metadata and content
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtHappy | |
      | namespaceUri | https://example.org/{run}/ext-happy | |
      | aliasUris | https://example.org/{run}/ext-happy-alias | |
      | description | Cached external vocabulary | |
      | sourceUri | https://example.org/{run}/ext-happy-source | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response status is 201
    And the response content type is "application/json"
    And the response header "Location" is "/external-vocabularies/@mapped:ExtHappy"
    And the response is the external vocabulary "ExtHappy" with namespaceUri "https://example.org/{run}/ext-happy" and aliasUris "https://example.org/{run}/ext-happy-alias"
    And the response JSON field "description" equals "Cached external vocabulary"
    And the response JSON field "sourceUri" equals "https://example.org/{run}/ext-happy-source"
    And the response JSON field "validationWarnings" is absent
    When I request the external vocabulary "ExtHappy"
    Then the response status is 200
    And the response is the external vocabulary "ExtHappy" with namespaceUri "https://example.org/{run}/ext-happy" and aliasUris "https://example.org/{run}/ext-happy-alias"
    When I request the content of external vocabulary "ExtHappy"
    Then the response is the content of external vocabulary "ExtHappy"

  @D30 @D56 @D73
  Scenario: Multiple alias URIs are returned in sent order and stored exactly as sent
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtAliasOrder | |
      | namespaceUri | https://example.org/{run}/alias-order-ns | |
      | aliasUris | https://example.org/{run}/alias-order-one# | |
      | aliasUris | https://example.org/{run}/alias-order-two/ | |
      | aliasUris | https://example.org/{run}/alias-order-three | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response status is 201
    And the response JSON array "aliasUris" has 3 items
    And the response JSON field "aliasUris.0" equals "https://example.org/{run}/alias-order-one#"
    And the response JSON field "aliasUris.1" equals "https://example.org/{run}/alias-order-two/"
    And the response JSON field "aliasUris.2" equals "https://example.org/{run}/alias-order-three"
    When I request the external vocabulary "ExtAliasOrder"
    Then the response status is 200
    And the response JSON array "aliasUris" has 3 items
    And the response JSON field "aliasUris.0" equals "https://example.org/{run}/alias-order-one#"
    And the response JSON field "aliasUris.1" equals "https://example.org/{run}/alias-order-two/"
    And the response JSON field "aliasUris.2" equals "https://example.org/{run}/alias-order-three"

  @D30 @D41 @D56 @D110 @D148
  Scenario: An external vocabulary without aliases or description always carries an empty alias list
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtNoAlias | |
      | namespaceUri | https://example.org/{run}/ext-noalias# | |
      | description |    | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response status is 201
    And the response is the external vocabulary "ExtNoAlias" with namespaceUri "https://example.org/{run}/ext-noalias#" and aliasUris ""
    And the response JSON array "aliasUris" has 0 items
    And the response JSON field "description" is absent

  @D30 @D41 @D9
  Scenario: External registration checks syntax only and does not run semantic validation
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtSemanticOk | |
      | namespaceUri | https://example.org/{run}/ext-semantic | |
      | vocabularyFile | @fixture:valid-syntax-semantic-error.ttl | ext.ttl |
    Then the response status is 201
    And the response JSON field "validationWarnings" is absent

  @D124 @D30 @D41
  Scenario: An external file with relative IRIs is accepted under the namespace URI base
    When I register external vocabulary "ExtRelativeBase" with namespaceUri "https://example.org/{run}/ext-relbase" and this Turtle file
      """
      @prefix ex: <https://example.org/extrel#> .
      <> a ex:Thing .
      """
    Then the response status is 201
    And the response is the external vocabulary "ExtRelativeBase" with namespaceUri "https://example.org/{run}/ext-relbase" and aliasUris ""

  @D41 @D30 @D9 @BLG-err-problem @negative
  Scenario: External registration rejects invalid Turtle syntax
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtSyntaxBad | |
      | namespaceUri | https://example.org/{run}/ext-syntax-bad | |
      | vocabularyFile | @fixture:syntax-invalid.ttl | ext.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has a syntax issue
    And the validation report has 1 issues
    When I request the external vocabulary "ExtSyntaxBad"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"

  @D70 @D41 @D9 @negative
  Scenario: External registration rejects a file with no statements
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtEmpty | |
      | namespaceUri | https://example.org/{run}/ext-empty | |
      | vocabularyFile | @empty | ext.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has an issue with detail "Vocabulary contains no statements" and location "document"

  @D30 @D55 @D66 @D147 @D73 @D56 @negative
  Scenario: External registration conflicts check name, namespace then alias
    Given an external vocabulary named "ExtBase" exists with namespaceUri "https://example.org/{run}/ext-base" and aliasUris "https://example.org/{run}/ext-base-alias"
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtBase | |
      | namespaceUri | https://example.org/{run}/ext-base/ | |
      | aliasUris | https://example.org/{run}/ext-base-alias | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response is a problem with status 409 and type "urn:problem-type:simpl:conflict"
    And the problem detail is "An external vocabulary with name '{name:ExtBase}' is already registered."
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtNamespaceConflict | |
      | namespaceUri | https://example.org/{run}/ext-base/ | |
      | aliasUris | https://example.org/{run}/ext-base-alias | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response is a problem with status 409 and type "urn:problem-type:simpl:conflict"
    And the problem detail is "An external vocabulary with namespace or alias 'https://example.org/{run}/ext-base/' is already registered."
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtAliasConflict | |
      | namespaceUri | https://example.org/{run}/ext-new-namespace | |
      | aliasUris | https://example.org/{run}/ext-base-alias# | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response is a problem with status 409 and type "urn:problem-type:simpl:conflict"
    And the problem detail is "An external vocabulary with namespace or alias 'https://example.org/{run}/ext-base-alias#' is already registered."
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:extbase | |
      | namespaceUri | https://example.org/{run}/ext-case-variant | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response is a problem with status 409 and type "urn:problem-type:simpl:conflict"
    And the problem detail contains "already registered."
    When I request the external vocabulary "ExtBase"
    Then the response status is 200
    When I request the external vocabulary "ExtNamespaceConflict"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    When I request the external vocabulary "ExtAliasConflict"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
  @D30 @D56
  Scenario: Internal and external vocabularies may share a name
    Given a vocabulary named "SharedName" exists
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:SharedName | |
      | namespaceUri | https://example.org/{run}/shared-name | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response status is 201
    When I request the vocabulary "SharedName"
    Then the response status is 200
    When I request the external vocabulary "SharedName"
    Then the response status is 200

  @D56 @D73 @D37 @D52 @Q2 @negative
  Scenario: External vocabulary fields and aliases are validated
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | ab | |
      | namespaceUri | https://example.org/{run}/ext-invalid-name | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "name"
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtBadUri | |
      | namespaceUri | not-a-uri | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "namespaceUri"
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtBadAliasUri | |
      | namespaceUri | https://example.org/{run}/ext-bad-alias-uri | |
      | aliasUris | alias-only | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "aliasUris"
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtBadSourceUri | |
      | namespaceUri | https://example.org/{run}/ext-bad-source-uri | |
      | sourceUri | source-only | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "sourceUri"
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtAliasEqualsNs | |
      | namespaceUri | https://example.org/{run}/ext-alias-eq | |
      | aliasUris | https://example.org/{run}/ext-alias-eq/ | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "aliasUris"
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtAliasDuplicate | |
      | namespaceUri | https://example.org/{run}/ext-alias-dup | |
      | aliasUris | https://example.org/{run}/ext-alias-dup-a | |
      | aliasUris | https://example.org/{run}/ext-alias-dup-a/ | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "aliasUris"
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtLongDescription | |
      | namespaceUri | https://example.org/{run}/ext-long-desc | |
      | description | @text:1001 | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "description"
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtCommaAlias | |
      | namespaceUri | https://example.org/{run}/ext-comma-alias | |
      | aliasUris | a,b | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "aliasUris"
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ExtUnknownField | |
      | namespaceUri | https://example.org/{run}/ext-unknown-field | |
      | unknownField | unwanted | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "unknownField"

  @D56 @Q2
  Scenario: The alias limit accepts twenty aliases and rejects twenty one
    When I register external vocabulary "ExtTwentyAliases" with 20 aliasUris and namespaceUri "https://example.org/{run}/ext-twenty"
    Then the response status is 201
    And the response JSON array "aliasUris" has 20 items
    When I register external vocabulary "ExtTwentyOneAliases" with 21 aliasUris and namespaceUri "https://example.org/{run}/ext-twenty-one"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "aliasUris"

  @D41 @D22 @D21 @D111 @negative
  Scenario: The external vocabulary list is paged in name order and accepts no filters or sort
    Given an external vocabulary named "ExtListA" exists with namespaceUri "https://example.org/{run}/ext-list-a"
    And an external vocabulary named "ExtListB" exists with namespaceUri "https://example.org/{run}/ext-list-b"
    Given I am authenticated as the administrator
    When I request every page of the external vocabulary list with pageSize 100
    Then the response status is 200
    And the response JSON field "page" equals "1"
    And the response JSON field "pageSize" equals "100"
    And the read external vocabulary list contains vocabulary "ExtListA"
    And the read external vocabulary list contains vocabulary "ExtListB"
    And the read external vocabulary list is ordered by name ascending
    And the response paging link "self" is present
    And every paging link carries page and pageSize as its first two parameters
    When I send a GET request to "/external-vocabularies?sort=name"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "sort"
    When I send a GET request to "/external-vocabularies?name=ExtListA"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "name"

  @D41 @D66 @D49 @BLG-err-problem @negative
  Scenario: Unknown and invalid external vocabulary names return 404 and 400
    Given I am authenticated as the administrator
    When I send a GET request to "/external-vocabularies/UnknownExternalName"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    And the problem detail is "External vocabulary with name 'UnknownExternalName' was not found."
    And the response has exactly one issue in "path" named "name"
    When I send a GET request to "/external-vocabularies/UnknownExternalName/content"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    And the problem detail is "External vocabulary with name 'UnknownExternalName' was not found."
    And the response has exactly one issue in "path" named "name"
    When I send a GET request to "/external-vocabularies/Bad-Name!"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "path" named "name" of type "urn:problem-type:belgif:input-validation:schemaViolation"
    When I send a DELETE request to "/external-vocabularies/UnknownExternalName"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    And the problem detail is "External vocabulary with name 'UnknownExternalName' was not found."
    And the response has exactly one issue in "path" named "name"

  @D41 @D66 @D30 @D73 @D52 @D15 @negative
  Scenario: External content lookup by namespace validates input and reports unknown URIs
    Given an external vocabulary named "ExtDownload" exists with namespaceUri "https://example.org/{run}/ext-download" and aliasUris "https://example.org/{run}/ext-download-alias"
    When I download external content for namespaceUri "https://example.org/{run}/ext-download"
    Then the response is the content of external vocabulary "ExtDownload"
    When I download external content for namespaceUri "https://example.org/{run}/ext-download-alias/"
    Then the response is the content of external vocabulary "ExtDownload"
    When I download external content for namespaceUri "https://example.org/{run}/no-such-namespace"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    And the problem detail is "External vocabulary with namespaceUri 'https://example.org/{run}/no-such-namespace' was not found."
    And the response has exactly one issue in "body" named "namespaceUri"
    When I download external content for namespaceUri "relative-uri"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "namespaceUri"
    When I send a POST request to "/external-vocabularies/content" with JSON body "{}"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "namespaceUri"
    When I send a POST request to "/external-vocabularies/content" with JSON
      """
      {"namespaceUri": "https://example.org/{run}/ext-download", "extra": 1}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "extra"
    When I send a POST request to "/external-vocabularies/content" with content type "text/plain" and body
      """
      {"namespaceUri": "https://example.org/{run}/ext-download"}
      """
    Then the response is a problem with status 415 and type "urn:problem-type:simpl:unsupportedMediaType"

  @D30 @D41 @D42 @D12 @D3
  Scenario: Deleting an external vocabulary removes it, leaves internal data and allows registration again
    Given an external vocabulary named "DeleteTarget" exists with namespaceUri "https://example.org/{run}/delete-target"
    When I create vocabulary "DeleteReference" with description "Uses external" and changelog "Initial version." and this Turtle file
      """
      @prefix ext: <https://example.org/{run}/delete-target#> .
      @prefix ex: <https://example.org/deleteref#> .
      ex:subject a ex:Type .
      """
    Then the response status is 201
    And the response validation warnings are empty
    And the current state of vocabulary "DeleteReference" is remembered as "deleteBefore"
    When I delete external vocabulary "DeleteTarget"
    Then the response status is 204
    And the response body is empty
    When I request the external vocabulary "DeleteTarget"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    When I request the content of external vocabulary "DeleteTarget"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    When I search external vocabularies with JSON
      """
      {"namespaceUri": "https://example.org/{run}/delete-target"}
      """
    Then the response status is 200
    And the response JSON field "total" equals "0"
    And the response JSON array "items" has 0 items
    When I request the vocabulary "DeleteReference"
    Then the response status is 200
    And the vocabulary "DeleteReference" matches the remembered state "deleteBefore"
    When I create a new version of "DeleteReference" with description "After removal" and changelog "Uses removed external" and this Turtle file
      """
      @prefix ext: <https://example.org/{run}/delete-target#> .
      @prefix ex: <https://example.org/deleteref#> .
      ex:subject a ex:Type .
      """
    Then the response status is 201
    And the response has 1 validation warnings
    And the response has a validation warning with code "externalReferenceSkipped" and location "prefix 'ext' -> 'https://example.org/{run}/delete-target#'"
    And the current state of vocabulary "DeleteReference" is remembered as "deleteAfterVersion"
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:DeleteTarget | |
      | namespaceUri | https://example.org/{run}/delete-target | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response status is 201
    When I request the vocabulary "DeleteReference"
    Then the response status is 200
    And the vocabulary "DeleteReference" matches the remembered state "deleteAfterVersion"
