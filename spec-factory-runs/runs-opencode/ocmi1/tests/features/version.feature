Feature: Creating a new vocabulary version

  @AC_SIMPL-18173_AC1 @AC_SIMPL-18187_AC2 @AC_SIMPL-18190_AC1 @D3 @D4 @D7 @D26 @D27 @D10 @D160
  Scenario: A new version gets the next number, is ACTIVE and deprecates older ACTIVE versions
    Given a vocabulary named "VersionHappy" exists
    And the version "1" of vocabulary "VersionHappy" metadata is remembered as "versionHappyV1"
    And 1200 milliseconds pass
    When I note the current UTC time as the reference time
    When I create a new version of "VersionHappy" with description "Version two description" and changelog "Added concepts" and this Turtle file
      """
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      @prefix own: <https://example.org/version-two#> .
      own:Scheme a skos:ConceptScheme ;
          skos:prefLabel "Version two"@en .
      """
    Then the response status is 201
    And the response content type is "application/json"
    And I remember the response JSON field "creationDate" as "newVersionHappyCreation"
    And the response header "Location" is "/vocabularies/@mapped:VersionHappy/versions/2"
    And the response is vocabulary "VersionHappy" version 2 with status "ACTIVE"
    And the response JSON field "description" equals "Version two description"
    And the response JSON field "changelog" equals "Added concepts"
    And the response JSON field "latestVersionHref" equals "/vocabularies/@mapped:VersionHappy/versions/2"
    And the response validation warnings are empty
    When I request version "1" of vocabulary "VersionHappy"
    Then the response status is 200
    And the response is vocabulary "VersionHappy" version 1 with status "DEPRECATED"
    And the response JSON field "latestVersionHref" equals "/vocabularies/@mapped:VersionHappy/versions/2"
    And the response JSON field "lastUpdateDate" equals the remembered value "newVersionHappyCreation"
    And the version "1" of vocabulary "VersionHappy" matches remembered metadata "versionHappyV1" except status, lastUpdateDate and latestVersionHref
    When I request the vocabulary "VersionHappy"
    Then the response status is 200
    And the response is the vocabulary "VersionHappy" with latest version 2 and status "ACTIVE"
    And the response JSON field "description" equals "Version two description"
    When I request the version history of "VersionHappy"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 2, totalPages 1
    And the response JSON field "items.0.version" equals "2"
    And the response JSON field "items.0.status" equals "ACTIVE"
    And the response JSON field "items.1.version" equals "1"
    And the response JSON field "items.1.status" equals "DEPRECATED"

  @AC_SIMPL-18173_AC1 @D3 @D4
  Scenario: A new version of a deprecated vocabulary leaves the vocabulary deprecated
    Given a vocabulary named "DeprecatedParent" exists
    And vocabulary "DeprecatedParent" has status "DEPRECATED"
    When I create a new version of "DeprecatedParent" with description "Second version" and changelog "Second change"
    Then the response status is 201
    And the response is vocabulary "DeprecatedParent" version 2 with status "ACTIVE"
    When I request the vocabulary "DeprecatedParent"
    Then the response status is 200
    And the response is the vocabulary "DeprecatedParent" with latest version 2 and status "DEPRECATED"

  @AC_SIMPL-18173_AC1 @D33 @D46
  Scenario: A description-only change creates a new version
    Given a vocabulary named "DescriptionOnly" exists
    When I create a new version of "DescriptionOnly" with the same content and description "Only the description changed" and changelog "Description update"
    Then the response status is 201
    And the response is vocabulary "DescriptionOnly" version 2 with status "ACTIVE"
    And the response JSON field "description" equals "Only the description changed"
    When I request version "1" of vocabulary "DescriptionOnly"
    Then the response is vocabulary "DescriptionOnly" version 1 with status "DEPRECATED"

  @AC_SIMPL-18173_AC1 @D8 @D46 @D51 @D194 @negative
  Scenario: Resubmitting the latest version unchanged is a 409 and deprecates nothing
    Given a vocabulary named "Identical" exists
    When I create a new version of "Identical" with the same content and description "Description for Identical" and changelog "Different changelog is not compared"
    Then the response is a problem with status 409 and type "urn:problem-type:simpl:conflict"
    And the problem detail is "Version 1 of vocabulary '{name:Identical}' already has this content and description."
    When I request the version history of "Identical"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 1, totalPages 1
    And the response JSON field "items.0.version" equals "1"
    And the response JSON field "items.0.status" equals "ACTIVE"
    When I create a new version of "Identical" with the same content and description "  Description for Identical  " and changelog "Whitespace around the same description"
    Then the response is a problem with status 409 and type "urn:problem-type:simpl:conflict"
    And the problem detail is "Version 1 of vocabulary '{name:Identical}' already has this content and description."
    When I request the version history of "Identical"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 1, totalPages 1
    And the response JSON field "items.0.version" equals "1"
    And the response JSON field "items.0.status" equals "ACTIVE"
    When I create a new version of "Identical" with the same content and description "Changed trimmed description" and changelog "Different description control"
    Then the response status is 201
    And the response is vocabulary "Identical" version 2 with status "ACTIVE"

  @AC_SIMPL-18190_AC2 @D7 @D52 @D8 @D51 @negative
  Scenario: A manual version form field is rejected and creates nothing
    Given a vocabulary named "ManualVersion" exists
    And the current state of vocabulary "ManualVersion" is remembered as "manualVersionBefore"
    When I send a multipart POST to "/vocabularies/@mapped:ManualVersion/versions" with parts
      | field | value | filename |
      | description | Manual version | |
      | changelog | Manual change | |
      | version | 2 | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "version"
    When I request the version history of "ManualVersion"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 1, totalPages 1
    And the response JSON field "items.0.version" equals "1"
    And the response JSON field "items.0.status" equals "ACTIVE"
    And the vocabulary "ManualVersion" matches the remembered state "manualVersionBefore"

  @AC_SIMPL-18173_AC2 @AC_SIMPL-18181_AC2 @AC_SIMPL-18183_AC2 @D8 @D9 @D10 @D51 @negative
  Scenario: Invalid new version data is rejected and leaves the existing version unchanged
    Given a vocabulary named "InvalidVersionData" exists
    And the current state of vocabulary "InvalidVersionData" is remembered as "invalidVersionBefore"
    When I send a multipart POST to "/vocabularies/@mapped:InvalidVersionData/versions" with parts
      | field | value | filename |
      | description | Missing changelog | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "changelog"
    When I send a multipart POST to "/vocabularies/@mapped:InvalidVersionData/versions" with parts
      | field | value | filename |
      | description | Syntax invalid | |
      | changelog | Change | |
      | vocabularyFile | @fixture:syntax-invalid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has a syntax issue
    When I send a multipart POST to "/vocabularies/@mapped:InvalidVersionData/versions" with parts
      | field | value | filename |
      | description | Semantic invalid | |
      | changelog | Change | |
      | vocabularyFile | @fixture:s1.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has an issue with detail "Literal value for object property" and location "statement '<https://example.org/s1#subject> <https://example.org/s1#prop> \"literal\"'"
    When I request the version history of "InvalidVersionData"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 1, totalPages 1
    And the response JSON field "items.0.version" equals "1"
    And the response JSON field "items.0.status" equals "ACTIVE"
    And the vocabulary "InvalidVersionData" matches the remembered state "invalidVersionBefore"

  @AC_SIMPL-18173_AC3 @D41 @D51 @D66 @BLG-err-problem @negative
  Scenario: Creating a version for an unknown vocabulary returns 404
    Given I am authenticated as the administrator
    When I send a multipart POST to "/vocabularies/@mapped:NoSuchTarget/versions" with parts
      | field | value | filename |
      | description | Unknown target | |
      | changelog | Change | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    And the problem detail is "Vocabulary with name '{name:NoSuchTarget}' was not found."
    And the response has exactly one issue in "path" named "vocabularyName"

  @AC_SIMPL-18173_AC6 @D15 @D51 @negative
  Scenario: A new version with an unsupported media type is rejected
    Given a vocabulary named "UnsupportedVersion" exists
    When I send a POST request to "/vocabularies/@mapped:UnsupportedVersion/versions" with content type "application/json" and body
      """
      {}
      """
    Then the response is a problem with status 415 and type "urn:problem-type:simpl:unsupportedMediaType"

  @AC_SIMPL-18173_AC4 @AC_SIMPL-18173_AC5 @D16 @D17 @D51 @negative
  Scenario: New version creation requires authentication and the admin role
    Given a vocabulary named "AuthVersion" exists
    Given I am not authenticated
    When I send a POST request to "/vocabularies/@mapped:AuthVersion/versions" without authentication
    Then the response is a problem with status 401 and type "urn:problem-type:simpl:unauthorized"
    Given I am authenticated as a viewer
    When I send a multipart POST to "/vocabularies/@mapped:AuthVersion/versions" with parts
      | field | value | filename |
      | description | Viewer version | |
      | changelog | Change | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"
    Given I am authenticated as a user without a role
    When I send a multipart POST to "/vocabularies/@mapped:AuthVersion/versions" with parts
      | field | value | filename |
      | description | No role version | |
      | changelog | Change | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"

  @AC_SIMPL-18184_AC1 @D11 @D12
  Scenario: Referencing an active internal version gives no deprecated warning
    Given a vocabulary named "RefActive" exists
    And a vocabulary named "RefActiveConsumer" exists
    When I create a new version of "RefActiveConsumer" with description "Active reference" and changelog "Use active" and this Turtle file
      """
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      @prefix own: <https://example.org/consumer#> .
      @prefix ref: <{contentBase}/content/{name:RefActive}/versions/1#> .
      own:Scheme a skos:ConceptScheme ;
          skos:prefLabel "Consumer"@en .
      """
    Then the response status is 201
    And the response validation warnings are empty

  @AC_SIMPL-18184_AC2 @D11 @D12 @D47 @D171
  Scenario: Referencing a deprecated internal version warns and recommends the latest ACTIVE version
    Given a vocabulary named "RefDeprecated" exists with 2 versions
    And a vocabulary named "RefDeprecatedConsumer" exists
    When I create a new version of "RefDeprecatedConsumer" with description "Deprecated reference" and changelog "Use deprecated" and this Turtle file
      """
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      @prefix own: <https://example.org/consumer#> .
      @prefix dep: <{contentBase}/content/{name:RefDeprecated}/versions/1#> .
      own:Scheme a skos:ConceptScheme ;
          skos:prefLabel "Consumer"@en .
      """
    Then the response status is 201
    And the response has 1 validation warnings
    And the response has a validation warning with code "deprecatedVocabularyReference" and description "Referenced internal vocabulary '{name:RefDeprecated}' version 1 is deprecated. Use version 2, the latest ACTIVE version."
    And the response has a validation warning with code "deprecatedVocabularyReference" and location "prefix 'dep' -> '{contentBase}/content/{name:RefDeprecated}/versions/1#'"

  @AC_SIMPL-18184_AC2 @D11 @D47 @D3 @D171
  Scenario: Referencing a version of a deprecated vocabulary warns without recommending a version
    Given a vocabulary named "RefVDep" exists
    And vocabulary "RefVDep" has status "DEPRECATED"
    And a vocabulary named "RefVDepConsumer" exists
    When I create a new version of "RefVDepConsumer" with description "Deprecated vocabulary reference" and changelog "Use deprecated vocabulary" and this Turtle file
      """
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      @prefix own: <https://example.org/consumer#> .
      @prefix dep: <{contentBase}/content/{name:RefVDep}#> .
      own:Scheme a skos:ConceptScheme ;
          skos:prefLabel "Consumer"@en .
      """
    Then the response status is 201
    And the response has 1 validation warnings
    And the response has a validation warning with code "deprecatedVocabularyReference" and description "Referenced internal vocabulary '{name:RefVDep}' version 1 is deprecated. The vocabulary '{name:RefVDep}' is deprecated."
    And the response has a validation warning with code "deprecatedVocabularyReference" and location "prefix 'dep' -> '{contentBase}/content/{name:RefVDep}#'"

  @AC_SIMPL-18184_AC3 @D9 @D12 @D47 @negative
  Scenario: Referencing a missing internal version is a validation error and creates nothing
    Given a vocabulary named "RefMissingConsumer" exists
    When I create a new version of "RefMissingConsumer" with description "Missing reference" and changelog "Use missing" and this Turtle file
      """
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      @prefix own: <https://example.org/consumer#> .
      @prefix miss: <{contentBase}/content/UnknownRefV/versions/1#> .
      own:Scheme a skos:ConceptScheme ;
          skos:prefLabel "Consumer"@en .
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has an issue with detail "Referenced internal vocabulary 'UnknownRefV' version 1 does not exist." and location "prefix 'miss' -> '{contentBase}/content/UnknownRefV/versions/1#'"
    When I request the version history of "RefMissingConsumer"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 1, totalPages 1
    And the response JSON field "items.0.status" equals "ACTIVE"

  @D46 @D51 @D7 @D52 @negative
  Scenario: Field checks run before the identical-version conflict
    Given a vocabulary named "IdenticalOrder" exists
    When I send a multipart POST to "/vocabularies/@mapped:IdenticalOrder/versions" with parts
      | field | value | filename |
      | description | Description for IdenticalOrder | |
      | changelog | Initial version. | |
      | version | 2 | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "version"

  @AC_SIMPL-18173_AC1 @D71 @D76 @Q1 @Q2
  Scenario: A new version with a file at the 5 MB limit completes within the time budget
    Given a vocabulary named "LargeVersion" exists
    When I send a multipart POST to "/vocabularies/@mapped:LargeVersion/versions" with parts
      | field | value | filename |
      | description | Large version | |
      | changelog | Large content | |
      | vocabularyFile | @large:5242880 | vocab.ttl |
    Then the response status is 201
    And the request completed within 30 seconds
