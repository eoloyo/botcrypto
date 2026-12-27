Feature: Authentication, authorisation and routing

  @AC_SIMPL-18196_AC3 @AC_SIMPL-18196_AC4 @D17 @D84 @D40 @D132 @D197 @OWT-A07 @BLG-err-problem @negative
  Scenario: Secured operations need a token
    Given I am not authenticated
    When I send a GET request to "/vocabularies"
    Then the response is a problem with status 401 and type "urn:problem-type:simpl:unauthorized"
    And the problem title is "Unauthorized"
    When I send a POST request to "/vocabularies"
    Then the response is a problem with status 401 and type "urn:problem-type:simpl:unauthorized"
    And the problem title is "Unauthorized"
    When I send a DELETE request to "/external-vocabularies/UnknownName"
    Then the response is a problem with status 401 and type "urn:problem-type:simpl:unauthorized"
    And the problem title is "Unauthorized"

  @AC_SIMPL-18196_AC2 @AC_SIMPL-18196_AC3 @AC_SIMPL-18196_AC4 @D16 @D17 @D38 @D41 @BLG-err-problem @negative
  Scenario: Every secured operation enforces token, role and viewer read/write matrix
    Given a vocabulary named "AccessAll" exists with 2 versions
    And an external vocabulary named "AccessAllExt" exists with namespaceUri "https://example.org/{run}/access-all-ext"
    When every secured operation is requested without a token
    Then every operation response is a 401 unauthorized problem
    When every secured operation is requested by a user without a role
    Then every operation response is a 403 forbidden problem
    When every secured read operation is requested by a viewer
    Then every operation response is 200
    When every secured write operation is requested by a viewer
    Then every operation response is a 403 forbidden problem

  @AC_SIMPL-18196_AC3 @E8 @D17 @D132 @OWT-A07 @negative
  Scenario: An expired token is rejected
    Given I hold an expired short-lived token
    When I send a GET request to "/vocabularies"
    Then the response is a problem with status 401 and type "urn:problem-type:simpl:unauthorized"
    And the problem title is "Unauthorized"

  @AC_SIMPL-18196_AC3 @E5 @E7 @D17 @D132 @OWT-A07 @negative
  Scenario: A token without the audience is rejected
    Given I hold a token from the client without the audience
    When I send a GET request to "/vocabularies"
    Then the response is a problem with status 401 and type "urn:problem-type:simpl:unauthorized"
    And the problem title is "Unauthorized"

  @AC_SIMPL-18196_AC3 @E5 @E7 @D17 @D132 @OWT-A07 @negative
  Scenario: A token from another issuer is rejected
    Given I hold a token from the other realm
    When I send a GET request to "/vocabularies"
    Then the response is a problem with status 401 and type "urn:problem-type:simpl:unauthorized"
    And the problem title is "Unauthorized"

  @AC_SIMPL-18196_AC2 @D16 @D17 @D197 @OWT-A07 @BLG-err-problem @negative
  Scenario: A user with no vocabulary role gets 403 on reads and writes
    Given a vocabulary named "NoRoleRead" exists
    And I am authenticated as a user without a role
    When I request the vocabulary "NoRoleRead"
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"
    And the problem title is "Forbidden"
    When I patch the status of vocabulary "NoRoleRead" to "DEPRECATED"
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"

  @AC_SIMPL-18196_AC2 @D16 @D17 @OWT-A07 @negative
  Scenario: A viewer gets 403 on write operations
    Given a vocabulary named "ViewerWrite" exists with 2 versions
    And an external vocabulary named "ViewerExternal" exists with namespaceUri "https://example.org/{run}/viewer-ext"
    And I am authenticated as a viewer
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ViewerNew | |
      | description | Viewer create | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"
    When I patch the status of vocabulary "ViewerWrite" to "DEPRECATED"
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"
    When I patch the status of version "1" of vocabulary "ViewerWrite" to "DEPRECATED"
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"
    When I delete external vocabulary "ViewerExternal"
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"
    When I send a multipart POST to "/external-vocabularies" with parts
      | field | value | filename |
      | name | @mapped:ViewerExtNew | |
      | namespaceUri | https://example.org/{run}/viewer-ext-new | |
      | vocabularyFile | @fixture:valid.ttl | ext.ttl |
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"

  @AC_SIMPL-18196_AC1 @D16 @D17 @D38 @D41 @D39
  Scenario: A viewer can read vocabularies and use read-only searches
    Given a vocabulary named "ViewerRead" exists with 2 versions
    And an external vocabulary named "ViewerReadExt" exists with namespaceUri "https://example.org/{run}/viewer-read-ext"
    And I am authenticated as a viewer
    When I request the vocabulary "ViewerRead"
    Then the response status is 200
    When I request the version history of "ViewerRead"
    Then the response status is 200
    When I request version "1" of vocabulary "ViewerRead"
    Then the response status is 200
    When I request the content of vocabulary "ViewerRead"
    Then the response status is 200
    When I search internal vocabularies with JSON
      """
      {"items": [{"name": "{name:ViewerRead}"}]}
      """
    Then the response status is 200
    When I search external vocabularies with JSON
      """
      {"namespaceUri": "https://example.org/{run}/viewer-read-ext"}
      """
    Then the response status is 200
    When I download external content for namespaceUri "https://example.org/{run}/viewer-read-ext"
    Then the response status is 200

  @D162 @D63 @D16 @D17 @negative
  Scenario: On reads 403 comes before 404, path validation and 406
    Given a vocabulary named "OrderRead" exists
    And I am authenticated as a user without a role
    When I request the vocabulary "NoSuchVocabularyName"
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"
    When I send a GET request to "/vocabularies/Bad-Name!"
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"
    When I send a GET request to "/vocabularies/NoSuchVocabularyName" with Accept "text/html"
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"

  @D162 @D63 @D21 @D49 @D67 @D133 @negative
  Scenario: On reads 406 comes before 400 and 400 before 404
    Given a vocabulary named "OrderReadAdmin" exists
    And I am authenticated as the administrator
    When I send a GET request to "/vocabularies/Bad-Name!" with Accept "text/html"
    Then the response is a problem with status 406 and type "urn:problem-type:simpl:notAcceptable"
    And the problem title is "Not Acceptable"
    And the response has no issues
    When I send a GET request to "/vocabularies/Bad-Name!"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "path" named "vocabularyName" of type "urn:problem-type:belgif:input-validation:schemaViolation"
    When I send a GET request to "/vocabularies/NoSuchVocabularyName?unexpected=1"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "query" named "unexpected"

  @D67 @D84 @D155 @negative
  Scenario: Unknown paths and actuator paths give 401 without a token and 404 with one
    Given I am not authenticated
    When I send a GET request to "/no-such-path"
    Then the response is a problem with status 401 and type "urn:problem-type:simpl:unauthorized"
    When I send a GET request to "/actuator/prometheus"
    Then the response is a problem with status 401 and type "urn:problem-type:simpl:unauthorized"
    Given I am authenticated as the administrator
    When I send a GET request to "/no-such-path"
    Then the response is a problem with status 404
    When I send a GET request to "/actuator/prometheus"
    Then the response is a problem with status 404

  @D139 @D67 @D84 @negative
  Scenario: A known method not declared on a path gets 405 with Allow before the token
    Given I am not authenticated
    When I send a PUT request to "/vocabularies"
    Then the response status is 405
    And the response content type is "application/problem+json"
    And the response header "Allow" is present
    And the response header "Allow" contains "GET"
    And the response header "Allow" contains "POST"
    When I send a PUT request to "/vocabularies/SomeVocabulary"
    Then the response status is 405
    And the response header "Allow" contains "GET"
    And the response header "Allow" contains "PATCH"

  @D126 @D172 @D67 @negative
  Scenario: HEAD and OPTIONS on declared paths get 405 with Allow
    Given I am not authenticated
    When I send a HEAD request to "/vocabularies"
    Then the response status is 405
    And the response header "Allow" is present
    And the response header "Allow" contains "GET"
    When I send an OPTIONS request to "/health"
    Then the response status is 405
    And the response header "Allow" contains "GET"

  @D172 @D67 @negative
  Scenario: HEAD and OPTIONS on an unknown path behave like an unknown path
    Given I am not authenticated
    When I send a HEAD request to "/no-such-path"
    Then the response status is 401
    And the response content type is "application/problem+json"
    When I send an OPTIONS request to "/no-such-path"
    Then the response is a problem with status 401 and type "urn:problem-type:simpl:unauthorized"
    Given I am authenticated as the administrator
    When I send a HEAD request to "/no-such-path"
    Then the response status is 404
    And the response content type is "application/problem+json"
    When I send an OPTIONS request to "/no-such-path"
    Then the response is a problem with status 404

  @D172 @D67 @negative
  Scenario: An unknown method gets 405 before the token and no Allow on an unknown path
    Given I am not authenticated
    When I send a QUERY request to "/vocabularies"
    Then the response status is 405
    And the response content type is "application/problem+json"
    When I send a QUERY request to "/no-such-path"
    Then the response status is 405
    And the response header "Allow" is absent

  @D166 @D67 @negative
  Scenario: TRACE is refused with 405 and Allow
    Given I am not authenticated
    When I send a TRACE request to "/vocabularies"
    Then the response status is 405
    And the response content type is "application/problem+json"
    And the response header "Allow" is present

  @D67 @D158 @BLG-err-problem @negative
  Scenario: An encoded slash in the path is refused before routing and before the token
    Given I am not authenticated
    When I send a GET request to "/vocabularies/foo%2Fbar"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has no issues

  @D17 @D51 @D63 @D15 @D133 @negative
  Scenario: On writes authentication and role come before media type checks
    Given I am not authenticated
    When I send a POST request to "/vocabularies" with content type "application/json" and body
      """
      {}
      """
    Then the response is a problem with status 401 and type "urn:problem-type:simpl:unauthorized"
    Given I am authenticated as a viewer
    When I send a POST request to "/vocabularies" with content type "application/json" and body
      """
      {}
      """
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"
    Given I am authenticated as the administrator
    When I send a POST request to "/vocabularies" with content type "application/json" and body
      """
      {}
      """
    Then the response is a problem with status 415 and type "urn:problem-type:simpl:unsupportedMediaType"

  @D51 @D52 @D37 @D66 @negative
  Scenario: A malformed request to an unknown vocabulary is a 400 before the 404
    Given I am authenticated as the administrator
    When I send a multipart POST to "/vocabularies/@mapped:UnknownTarget/versions" with parts
      | field | value | filename |
      | description | Missing changelog | |
      | vocabularyFile | @fixture:valid.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "changelog"

  @D51 @D15 @D9 @negative
  Scenario: A duplicate vocabulary name is a 409 before content validation
    Given a vocabulary named "DuplicateOrder" exists
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:DuplicateOrder | |
      | description | Duplicate description | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:syntax-invalid.ttl | vocab.ttl |
    Then the response is a problem with status 409 and type "urn:problem-type:simpl:conflict"
    And the problem detail is "Vocabulary with name '{name:DuplicateOrder}' already exists."

  @D77 @D139 @D67 @negative
  Scenario: Fixed path segments win over vocabulary name parameters
    Given I am not authenticated
    When I send a GET request to "/vocabularies/searches"
    Then the response status is 405
    And the response header "Allow" contains "POST"
    When I send a GET request to "/external-vocabularies/content"
    Then the response status is 405
    And the response header "Allow" contains "POST"
