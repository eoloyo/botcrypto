Feature: Protocol, limits and request validation

  @BLG-err-problem @BLG-prb-type @API-45 @API-46 @API-47 @D48 @D79 @D104 @D17 @negative
  Scenario: Error responses use problem+json with the decided types
    Given a vocabulary named "ProblemFormat" exists
    Given I am authenticated as the administrator
    When I send a GET request to "/vocabularies/Bad-Name!"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    When I request the vocabulary "UnknownProblemName"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    When I patch the status of vocabulary "ProblemFormat" to "ACTIVE"
    Then the response is a problem with status 409 and type "urn:problem-type:simpl:conflict"
    When I send a POST request to "/vocabularies/@mapped:ProblemFormat/versions" with content type "application/json" and body
      """
      {}
      """
    Then the response is a problem with status 415 and type "urn:problem-type:simpl:unsupportedMediaType"
    When I send a GET request to "/vocabularies" with Accept "text/html"
    Then the response is a problem with status 406 and type "urn:problem-type:simpl:notAcceptable"
    Given I am not authenticated
    When I send a GET request to "/vocabularies"
    Then the response is a problem with status 401 and type "urn:problem-type:simpl:unauthorized"
    Given I am authenticated as a viewer
    When I patch the status of vocabulary "ProblemFormat" to "DEPRECATED"
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"
    Given I am authenticated as the administrator
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:TooLargePart | |
      | description | Too large | |
      | changelog | Initial version. | |
      | vocabularyFile | @large:5242881 | vocab.ttl |
    Then the response is a problem with status 413 and type "urn:problem-type:simpl:payloadTooLarge"
    And the response has exactly one issue in "body" named "vocabularyFile"

  @D169 @D52 @negative
  Scenario: More than 64 multipart parts is rejected with the body issue before unknown fields
    When I send a multipart POST to "/vocabularies" with a valid file and 61 extra unknown parts
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "body" named "body"

  @D169 @D76 @Q2 @negative
  Scenario: Exactly 64 multipart parts is not rejected by the part count
    When I send a multipart POST to "/vocabularies" with a valid file and 60 extra unknown parts
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "unknownField0"
    And the response has no issue in "body" named "body"

  @D15 @D37 @D76 @D169 @Q2 @negative
  Scenario: A large known non-file part within 6 MB is checked by its field rule
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:LargeKnownPart | |
      | description | @text:100000 | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "description"
    And no vocabulary named "LargeKnownPart" was stored

  @D76 @D169 @NFR-04
  Scenario: A request body of exactly 6 MB reaches the shape check
    When I send a multipart POST to "/vocabularies" with a valid file and a total body of 6291456 bytes
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "unknownField"
    And no vocabulary named "ExactSixMb" was stored

  @D121 @D70 @D52
  Scenario: A multipart part with an empty name is ignored
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:EmptyPartName | |
      | description | Empty part name | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
      | @blank | ignored value | |
    Then the response status is 201
    And the response is vocabulary "EmptyPartName" version 1 with status "ACTIVE"

  @D195 @D52 @negative
  Scenario: A single-valued form field sent twice is rejected
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:DuplicateField | |
      | name | @mapped:DuplicateFieldOther | |
      | description | Duplicate field | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "body" named "name"

  @D169 @D76 @D15 @NFR-04 @negative
  Scenario: A multipart request above 6 MB is rejected without issues
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:WholeTooLarge | |
      | description | Whole request too large | |
      | changelog | Initial version. | |
      | vocabularyFile | @large:4194304 | vocab.ttl |
      | unknownField | @large:2200000 | |
    Then the response is a problem with status 413 and type "urn:problem-type:simpl:payloadTooLarge"
    And the response has no issues
    And no vocabulary was stored with the scenario prefix

  @D112 @D91 @D168 @negative
  Scenario: Integer query values must be plain digits within the 32-bit range
    Given I am authenticated as the administrator
    When I send a GET request to "/vocabularies?page=1e1"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "page"
    When I send a GET request to "/vocabularies?page=+2"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "page"
    When I send a GET request to "/vocabularies?page=%202"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "page"
    When I send a GET request to "/vocabularies?page=2147483648"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "page"
    When I send a POST request to "/vocabularies/searches" with content type "application/json" and body
      """
      {"items": [{"name": "SomeValidName", "version": 1e1}]}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "items[0].version"
    When I send a POST request to "/vocabularies/searches" with content type "application/json" and body
      """
      {"items": [{"name": "SomeValidName", "version": 2147483648}]}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "items[0].version"

  @D17 @D51 @D52 @D21 @D15 @negative
  Scenario: Query parameters are rejected on POST, PATCH and DELETE operations
    Given a vocabulary named "QueryWrite" exists
    And an external vocabulary named "QueryWriteExt" exists with namespaceUri "https://example.org/{run}/query-write-ext"
    Given I am authenticated as the administrator
    When I send a multipart POST to "/vocabularies/@mapped:QueryWrite/versions?extra=1" with parts
      | field | value | filename |
      | description | Query parameter on POST | |
      | changelog | Change | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "extra"
    When I send a PATCH request to "/vocabularies/@mapped:QueryWrite/versions/1?extra=1" with JSON
      """
      {"status": "DEPRECATED"}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "extra"
    When I send a DELETE request to "/external-vocabularies/@mapped:QueryWriteExt?extra=1"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "extra"
    When I request the vocabulary "QueryWrite"
    Then the response status is 200
    And the vocabulary "QueryWrite" matches the remembered state "queryWriteBefore"
    When I request the external vocabulary "QueryWriteExt"
    Then the response status is 200

  @D158 @D178 @D122 @NFR-04 @negative
  Scenario: A URL that is too long gets 414 and headers that are too large get 431
    Given I am authenticated as the administrator
    When I send a GET request to a path of 100000 characters
    Then the response status is 414
    And the response content type is "application/problem+json"
    When I send a GET request to "/health" with a header of 100000 characters
    Then the response status is 431
    And the response content type is "application/problem+json"

  @OWA-API3 @D52 @negative
  Scenario: Unknown JSON properties are rejected and cannot set server fields
    Given a vocabulary named "JsonUnknown" exists
    When I send a POST request to "/vocabularies/searches" with JSON
      """
      {"items": [{"name": "@mapped:JsonUnknown", "version": 1, "extra": true}]}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body"
    When I send a PATCH request to "/vocabularies/@mapped:JsonUnknown" with JSON
      """
      {"status": "DEPRECATED", "lastUpdateDate": "2000-01-01T00:00:00Z"}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "lastUpdateDate"
    When I request the vocabulary "JsonUnknown"
    Then the response is the vocabulary "JsonUnknown" with latest version 1 and status "ACTIVE"
