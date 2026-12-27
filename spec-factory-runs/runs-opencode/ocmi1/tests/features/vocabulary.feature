Feature: Vocabulary creation, retrieval and version history

  @AC_SIMPL-18170_AC1 @AC_SIMPL-18170_AC2 @AC_SIMPL-18187_AC1 @AC_SIMPL-18190_AC1 @AC_SIMPL-18194_AC2 @AC_SIMPL-18181_AC1 @AC_SIMPL-18183_AC1 @AC_SIMPL-18196_AC1 @D5 @D6 @D7 @D10 @D25 @D26 @D27 @D28 @D31 @D165
  Scenario: Creating a vocabulary creates version 1 ACTIVE with the provided metadata
    When I create vocabulary "CreateHappy" with description "Healthcare vocabulary" and changelog "Initial version." and this Turtle file
      """
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      @prefix own: <https://example.org/healthcare#> .
      own:Scheme a skos:ConceptScheme ;
          skos:prefLabel "Healthcare"@en .
      """
    Then the response status is 201
    And the response content type is "application/json"
    And the response header "Location" is "/vocabularies/@mapped:CreateHappy/versions/1"
    And the response is vocabulary "CreateHappy" version 1 with status "ACTIVE"
    And the response JSON field "description" equals "Healthcare vocabulary"
    And the response JSON field "changelog" equals "Initial version."
    And the response JSON field "latestVersionHref" equals "/vocabularies/@mapped:CreateHappy/versions/1"
    And the response validation warnings are empty
    When I request the vocabulary "CreateHappy"
    Then the response status is 200
    And the response is the vocabulary "CreateHappy" with latest version 1 and status "ACTIVE"
    And the response JSON field "description" equals "Healthcare vocabulary"
    When I request the version history of "CreateHappy"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 1, totalPages 1
    And the response items contain vocabulary "CreateHappy"
    When I request the vocabulary list for this scenario
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 1, totalPages 1
    And the response items contain vocabulary "CreateHappy"

  @AC_SIMPL-18170_AC3 @D15 @D37 @D54 @D51 @D8 @BLG-err-problem @negative
  Scenario: A duplicate vocabulary name is rejected case-insensitively and stores nothing new
    Given a vocabulary named "CreateDup" exists
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:CreateDup | |
      | description | Duplicate description | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 409 and type "urn:problem-type:simpl:conflict"
    And the problem detail is "Vocabulary with name '{name:CreateDup}' already exists."
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:createdup | |
      | description | Duplicate description case | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 409 and type "urn:problem-type:simpl:conflict"
    And the problem detail contains "already exists."
    When I request the vocabulary list for this scenario
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 1, totalPages 1
    And the response items contain vocabulary "CreateDup"
    And the response items do not contain vocabulary "createdup"

  @AC_SIMPL-18170_AC3 @D37 @D51 @D52 @D8 @negative
  Scenario: Missing and invalid vocabulary fields are rejected
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:MissingFields | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "description"
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:MissingFields | |
      | description | Missing changelog | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "changelog"
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:MissingFields | |
      | description | Missing file | |
      | changelog | Initial version. | |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "vocabularyFile"
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | ab | |
      | description | Too short name | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "name"
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | lowercase | |
      | description | Lowercase name | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "name"
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:BlankDesc | |
      | description |    | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "description"
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:BlankChangelog | |
      | description | Description | |
      | changelog |    | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "changelog"
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:MissingFields | |
      | description | Description | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
      | unknownField | unwanted | |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "unknownField"
    And no vocabulary with raw name "ab" was stored
    And no vocabulary with raw name "lowercase" was stored
    And no vocabulary named "MissingFields" was stored
    And no vocabulary named "BlankDesc" was stored
    And no vocabulary named "BlankChangelog" was stored

  @AC_SIMPL-18170_AC3 @D15 @D37 @D52 @D76 @D169 @Q2 @negative
  Scenario: Field limits accept the limit and reject one above or below
    When I create a vocabulary with a unique 3-character name
    Then the response status is 201
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @name:64 | |
      | description | @text:1000 | |
      | changelog | @text:1000 | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response status is 201
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @name:65 | |
      | description | Description | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "name"
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:LongDesc | |
      | description | @text:1001 | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "description"
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:LongChangelog | |
      | description | Description | |
      | changelog | @text:1001 | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "changelog"

  @AC_SIMPL-18170_AC3 @AC_SIMPL-18181_AC2 @AC_SIMPL-18194_AC1 @D8 @D9 @D10 @D14 @D65 @BLG-err-problem @negative
  Scenario: A syntax error returns one structured syntax issue and stores nothing
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:SyntaxBad | |
      | description | Syntax error case | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:syntax-invalid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And every validation issue has in "body", name "vocabularyFile" and type "urn:problem-type:belgif:input-validation:invalidInput"
    And the validation report has a syntax issue
    And no vocabulary was stored with the scenario prefix

  @AC_SIMPL-18170_AC3 @AC_SIMPL-18183_AC2 @AC_SIMPL-18194_AC1 @D8 @D9 @D10 @D65 @BLG-err-problem @negative
  Scenario: A semantic error returns a structured validation report and stores nothing
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:SemanticBad | |
      | description | Semantic error case | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:s1.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And every validation issue has in "body", name "vocabularyFile" and type "urn:problem-type:belgif:input-validation:invalidInput"
    And the validation report has an issue with detail "Literal value for object property" and location "statement '<https://example.org/s1#subject> <https://example.org/s1#prop> \"literal\"'"
    And no vocabulary was stored with the scenario prefix

  @AC_SIMPL-18194_AC2 @D10 @D12 @D65
  Scenario: An external reference gives a validation warning on creation and is not stored
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:WarnExternal | |
      | description | External warning case | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:warning-external.ttl | vocab.ttl |
    Then the response status is 201
    And the response is vocabulary "WarnExternal" version 1 with status "ACTIVE"
    And the response has 1 validation warnings
    And the response has a validation warning with code "externalReferenceSkipped" and location "prefix 'ext' -> 'https://external.example/ns/'"
    When I request version "1" of vocabulary "WarnExternal"
    Then the response status is 200
    And the response JSON field "validationWarnings" is absent
    When I request the version history of "WarnExternal"
    Then the response status is 200
    And the response JSON field "items.0.validationWarnings" is absent

  @AC_SIMPL-18170_AC3 @D8 @D9 @D10 @D70 @negative
  Scenario: An empty vocabulary file fails semantic validation with no statements
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:EmptyFile | |
      | description | Empty file case | |
      | changelog | Initial version. | |
      | vocabularyFile | @empty | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has an issue with detail "Vocabulary contains no statements" and location "document"
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:PrefixesNoStatements | |
      | description | Prefixes only case | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:s6-prefixes.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has an issue with detail "Vocabulary contains no statements" and location "document"
    And no vocabulary was stored with the scenario prefix

  @AC_SIMPL-18166_AC1 @AC_SIMPL-18170_AC2 @D25 @D26 @D27 @D28 @D5
  Scenario: Getting a vocabulary and its versions returns the stored metadata
    Given a vocabulary named "GetVersion" exists with 2 versions
    When I request version "1" of vocabulary "GetVersion"
    Then the response status is 200
    And the response is vocabulary "GetVersion" version 1 with status "DEPRECATED"
    And the response JSON field "latestVersionHref" equals "/vocabularies/@mapped:GetVersion/versions/2"
    And the response JSON field "description" equals "Description for GetVersion"
    And the response JSON field "changelog" equals "Initial version."
    And the response JSON field "contentHref" equals "{contentBase}/content/@mapped:GetVersion/versions/1"
    When I request version "2" of vocabulary "GetVersion"
    Then the response status is 200
    And the response is vocabulary "GetVersion" version 2 with status "ACTIVE"
    And the response JSON field "latestVersionHref" equals "/vocabularies/@mapped:GetVersion/versions/2"
    And the response JSON field "description" equals "Description for GetVersion version 2"
    And the response JSON field "contentHref" equals "{contentBase}/content/@mapped:GetVersion/versions/2"
    When I request version "1" content of vocabulary "GetVersion"
    Then the response is the content of vocabulary "GetVersion" version 1
    When I request the content of vocabulary "GetVersion"
    Then the response is the latest content of vocabulary "GetVersion"
    When I request the vocabulary "GetVersion"
    Then the response status is 200
    And the response is the vocabulary "GetVersion" with latest version 2 and status "ACTIVE"
    And the response JSON field "description" equals "Description for GetVersion version 2"
    And the response JSON field "contentHref" equals "{contentBase}/content/@mapped:GetVersion"

  @AC_SIMPL-18166_AC2 @D55 @D66 @D204 @BLG-err-problem @negative
  Scenario: Getting an unknown version returns 404 with the decided text
    Given a vocabulary named "MissingVersion" exists
    When I request version "9" of vocabulary "MissingVersion"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    And the problem detail is "Version 9 of vocabulary '{name:MissingVersion}' was not found."
    And the response has exactly one issue in "path" named "version"

  @AC_SIMPL-18168_AC2 @D24 @D66 @BLG-err-problem @negative
  Scenario: An unknown vocabulary returns 404 on details and version history
    Given I am authenticated as the administrator
    When I request the vocabulary "UnknownVocabularyName"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    And the problem detail is "Vocabulary with name 'UnknownVocabularyName' was not found."
    And the response has exactly one issue in "path" named "vocabularyName"
    When I request the version history of "UnknownVocabularyName"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    And the problem detail is "Vocabulary with name 'UnknownVocabularyName' was not found."
    And the response has exactly one issue in "path" named "vocabularyName"

  @D49 @D91 @D112 @D116 @D162 @BLG-err-problem @negative
  Scenario: Invalid path names and versions are rejected with 400
    Given a vocabulary named "PathValidation" exists
    Given I am authenticated as the administrator
    When I send a GET request to "/vocabularies/Bad-Name!"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "path" named "vocabularyName" of type "urn:problem-type:belgif:input-validation:schemaViolation"
    When I request version "0" of vocabulary "PathValidation"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "path" named "version" of type "urn:problem-type:belgif:input-validation:schemaViolation"
    When I request version "2.0" of vocabulary "PathValidation"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "path" named "version"
    When I request version "1e1" of vocabulary "PathValidation"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "path" named "version"
    When I request version "+1" of vocabulary "PathValidation"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "path" named "version"
    When I request version "2147483648" of vocabulary "PathValidation"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "path" named "version"

  @D54 @D66 @negative
  Scenario: Path lookup is case sensitive
    Given a vocabulary named "CaseSensitive" exists
    When I request the vocabulary of "CaseSensitive" with its name in different case
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    And the problem detail contains "was not found."

  @AC_SIMPL-18168_AC1 @D23 @D26 @D27 @D5
  Scenario: The version history lists all versions newest first with metadata
    Given a vocabulary named "History" exists with 3 versions
    When I request the version history of "History"
    Then the response status is 200
    And the response has paging page 1, pageSize 20, total 3, totalPages 1
    And the response items are ordered by "version" descending
    And the response JSON field "items.0.version" equals "3"
    And the response JSON field "items.0.status" equals "ACTIVE"
    And the response JSON field "items.0.createdBy" equals "{adminEmail}"
    And the response JSON field "items.0.href" equals "/vocabularies/@mapped:History/versions/3"
    And the response JSON field "items.1.version" equals "2"
    And the response JSON field "items.1.status" equals "DEPRECATED"
    And the response JSON field "items.2.version" equals "1"
    And the response JSON field "items.2.status" equals "DEPRECATED"

  @AC_SIMPL-18168_AC1 @D23 @D154 @D196 @D128 @D21 @negative
  Scenario: Version history sorting supports the decided fields and rejects others
    Given a vocabulary named "VersionSort" exists
    And 1200 milliseconds pass
    And I create a new version of "VersionSort" with description "Version 2" and changelog "Change 2"
    And 1200 milliseconds pass
    And I create a new version of "VersionSort" with description "Version 3" and changelog "Change 3"
    And 1200 milliseconds pass
    And I create a new version of "VersionSort" with description "Version 4" and changelog "Change 4"
    When I request the version history of "VersionSort" with query "sort=name"
    Then the response status is 200
    And the response JSON field "items.0.version" equals "4"
    And the response JSON field "items.3.version" equals "1"
    When I request the version history of "VersionSort" with query "sort=-name"
    Then the response status is 200
    And the response JSON field "items.0.version" equals "4"
    And the response JSON field "items.3.version" equals "1"
    When I request the version history of "VersionSort" with query "sort=status"
    Then the response status is 200
    And the response JSON field "items.0.version" equals "4"
    And the response JSON field "items.1.version" equals "3"
    And the response JSON field "items.2.version" equals "2"
    And the response JSON field "items.3.version" equals "1"
    When I request the version history of "VersionSort" with query "sort=-status"
    Then the response status is 200
    And the response JSON field "items.0.version" equals "3"
    And the response JSON field "items.1.version" equals "2"
    And the response JSON field "items.2.version" equals "1"
    And the response JSON field "items.3.version" equals "4"
    When I request the version history of "VersionSort" with query "sort=creationDate"
    Then the response status is 200
    And the response JSON field "items.0.version" equals "1"
    And the response JSON field "items.3.version" equals "4"
    When I request the version history of "VersionSort" with query "sort=-creationDate"
    Then the response status is 200
    And the response JSON field "items.0.version" equals "4"
    And the response JSON field "items.3.version" equals "1"
    When I request the version history of "VersionSort" with query "sort=bad"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "sort"
