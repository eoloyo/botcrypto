Feature: Vocabulary and version status changes

  @AC_SIMPL-18175_AC1 @AC_SIMPL-18196_AC1 @D3 @D4 @D25 @D160 @D208
  Scenario: A vocabulary status can be changed to DEPRECATED and back to ACTIVE
    Given a vocabulary named "StatusChange" exists with 2 versions
    And 1200 milliseconds pass
    When I note the current UTC time as the reference time
    When I patch the status of vocabulary "StatusChange" to "DEPRECATED"
    Then the response status is 200
    And the response is the vocabulary "StatusChange" with latest version 2 and status "DEPRECATED"
    And the response JSON field "lastUpdateDate" is not before the reference time
    When I request the vocabulary "StatusChange"
    Then the response status is 200
    And the response is the vocabulary "StatusChange" with latest version 2 and status "DEPRECATED"
    When I request version "2" of vocabulary "StatusChange"
    Then the response is vocabulary "StatusChange" version 2 with status "ACTIVE"
    When I request version "1" of vocabulary "StatusChange"
    Then the response is vocabulary "StatusChange" version 1 with status "DEPRECATED"
    And 1200 milliseconds pass
    And I note the current UTC time as the reference time
    When I patch the status of vocabulary "StatusChange" to "ACTIVE"
    Then the response status is 200
    And the response is the vocabulary "StatusChange" with latest version 2 and status "ACTIVE"
    And the response JSON field "lastUpdateDate" is not before the reference time
    When I request version "2" of vocabulary "StatusChange"
    Then the response is vocabulary "StatusChange" version 2 with status "ACTIVE"

  @D4 @D160 @BLG-err-problem @negative
  Scenario: A same-status vocabulary request is a 409 and changes nothing
    Given a vocabulary named "SameStatus" exists
    When I patch the status of vocabulary "SameStatus" to "ACTIVE"
    Then the response is a problem with status 409 and type "urn:problem-type:simpl:conflict"
    And the problem detail is "Vocabulary is already in status ACTIVE"
    When I patch the status of vocabulary "SameStatus" to "DEPRECATED"
    Then the response status is 200
    And I remember the response JSON field "lastUpdateDate" as "beforeSameStatus"
    And the current state of vocabulary "SameStatus" is remembered as "sameStatusBefore"
    And 1200 milliseconds pass
    When I patch the status of vocabulary "SameStatus" to "DEPRECATED"
    Then the response is a problem with status 409 and type "urn:problem-type:simpl:conflict"
    And the problem detail is "Vocabulary is already in status DEPRECATED"
    When I request the vocabulary "SameStatus"
    Then the response status is 200
    And the response JSON field "lastUpdateDate" equals the remembered value "beforeSameStatus"
    And the vocabulary "SameStatus" matches the remembered state "sameStatusBefore"

  @AC_SIMPL-18175_AC3 @D4 @D8 @D52 @negative
  Scenario: An unsupported vocabulary status is rejected and leaves the status unchanged
    Given a vocabulary named "UnsupportedStatus" exists
    When I patch the status of vocabulary "UnsupportedStatus" to "ARCHIVED"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "status"
    When I send a PATCH request to "/vocabularies/@mapped:UnsupportedStatus" with JSON
      """
      {"status": "active"}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "status"
    When I request the vocabulary "UnsupportedStatus"
    Then the response is the vocabulary "UnsupportedStatus" with latest version 1 and status "ACTIVE"

  @AC_SIMPL-18175_AC2 @D66 @D204 @BLG-err-problem @negative
  Scenario: Changing the status of an unknown vocabulary returns 404
    Given I am authenticated as the administrator
    When I patch the status of vocabulary "UnknownStatusName" to "DEPRECATED"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    And the problem detail is "Vocabulary with name 'UnknownStatusName' was not found."
    And the response has exactly one issue in "path" named "vocabularyName"

  @D49 @D52 @D21 @D15 @BLG-err-problem @negative
  Scenario: Invalid vocabulary status requests are rejected by shape and media type
    Given a vocabulary named "PatchValidation" exists
    When I send a PATCH request to "/vocabularies/Bad-Name!" with JSON
      """
      {"status": "DEPRECATED"}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "path" named "vocabularyName" of type "urn:problem-type:belgif:input-validation:schemaViolation"
    When I send a PATCH request to "/vocabularies/@mapped:PatchValidation" with JSON
      """
      {"status": "DEPRECATED", "extra": true}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "extra"
    When I send a PATCH request to "/vocabularies/@mapped:PatchValidation?unexpected=1" with JSON
      """
      {"status": "DEPRECATED"}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "unexpected"
    When I send a PATCH request to "/vocabularies/@mapped:PatchValidation" with content type "text/plain" and body
      """
      {"status": "DEPRECATED"}
      """
    Then the response is a problem with status 415 and type "urn:problem-type:simpl:unsupportedMediaType"

  @D16 @D17 @OWT-A07 @negative
  Scenario: Changing a status requires authentication and the admin role
    Given a vocabulary named "PatchAuth" exists
    Given I am not authenticated
    When I send a PATCH request to "/vocabularies/@mapped:PatchAuth" without authentication
    Then the response is a problem with status 401 and type "urn:problem-type:simpl:unauthorized"
    Given I am authenticated as a viewer
    When I patch the status of vocabulary "PatchAuth" to "DEPRECATED"
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"
    Given I am authenticated as a user without a role
    When I patch the status of vocabulary "PatchAuth" to "DEPRECATED"
    Then the response is a problem with status 403 and type "urn:problem-type:simpl:forbidden"

  @D4 @D160 @D3 @D41
  Scenario: Changing a version status updates both version and vocabulary update times
    Given a vocabulary named "VersionStatus" exists with 2 versions
    And 1200 milliseconds pass
    When I note the current UTC time as the reference time
    When I patch the status of version "2" of vocabulary "VersionStatus" to "DEPRECATED"
    Then the response status is 200
    And the response is vocabulary "VersionStatus" version 2 with status "DEPRECATED"
    And the response JSON field "lastUpdateDate" is not before the reference time
    When I request version "2" of vocabulary "VersionStatus"
    Then the response is vocabulary "VersionStatus" version 2 with status "DEPRECATED"
    When I request the vocabulary "VersionStatus"
    Then the response is the vocabulary "VersionStatus" with latest version 2 and status "ACTIVE"
    And the response JSON field "lastUpdateDate" is not before the reference time

  @D4 @D3
  Scenario: A reactivated older version stays ACTIVE until the next version deprecates all older versions
    Given a vocabulary named "Reactivation" exists with 3 versions
    When I patch the status of version "1" of vocabulary "Reactivation" to "ACTIVE"
    Then the response status is 200
    And the response is vocabulary "Reactivation" version 1 with status "ACTIVE"
    When I request the version history of "Reactivation"
    Then the response status is 200
    And the response JSON field "items.0.version" equals "3"
    And the response JSON field "items.0.status" equals "ACTIVE"
    And the response JSON field "items.2.version" equals "1"
    And the response JSON field "items.2.status" equals "ACTIVE"
    When I create a new version of "Reactivation" with description "Version four" and changelog "Fourth change"
    Then the response status is 201
    And the response is vocabulary "Reactivation" version 4 with status "ACTIVE"
    When I request the version history of "Reactivation"
    Then the response status is 200
    And the response JSON field "items.0.version" equals "4"
    And the response JSON field "items.0.status" equals "ACTIVE"
    And the response JSON field "items.1.version" equals "3"
    And the response JSON field "items.1.status" equals "DEPRECATED"
    And the response JSON field "items.2.version" equals "2"
    And the response JSON field "items.2.status" equals "DEPRECATED"
    And the response JSON field "items.3.version" equals "1"
    And the response JSON field "items.3.status" equals "DEPRECATED"

  @D4 @D160 @negative
  Scenario: Same-status version requests are 409 with the decided detail
    Given a vocabulary named "VersionSame" exists with 2 versions
    And the current state of vocabulary "VersionSame" is remembered as "versionSameBefore"
    When I patch the status of version "1" of vocabulary "VersionSame" to "DEPRECATED"
    Then the response is a problem with status 409 and type "urn:problem-type:simpl:conflict"
    And the problem detail is "Vocabulary version is already in status DEPRECATED"
    When I patch the status of version "2" of vocabulary "VersionSame" to "ACTIVE"
    Then the response is a problem with status 409 and type "urn:problem-type:simpl:conflict"
    And the problem detail is "Vocabulary version is already in status ACTIVE"
    And the vocabulary "VersionSame" matches the remembered state "versionSameBefore"

  @D41 @D55 @D49 @D91 @D4 @D52 @D66 @negative
  Scenario: Invalid version status requests return the decided errors
    Given a vocabulary named "VersionErrors" exists
    When I patch the status of version "9" of vocabulary "VersionErrors" to "DEPRECATED"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    And the problem detail is "Version 9 of vocabulary '{name:VersionErrors}' was not found."
    When I patch the status of version "1" of vocabulary "UnknownStatusName" to "DEPRECATED"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    And the problem detail is "Vocabulary with name 'UnknownStatusName' was not found."
    When I patch the status of version "0" of vocabulary "VersionErrors" to "DEPRECATED"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "path" named "version"
    When I patch the status of version "1" of vocabulary "VersionErrors" to "ARCHIVED"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "status"
    When I send a PATCH request to "/vocabularies/@mapped:VersionErrors/versions/1" with JSON
      """
      {"status": "DEPRECATED", "extra": true}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "extra"
    When I request version "1" of vocabulary "VersionErrors"
    Then the response is vocabulary "VersionErrors" version 1 with status "ACTIVE"
