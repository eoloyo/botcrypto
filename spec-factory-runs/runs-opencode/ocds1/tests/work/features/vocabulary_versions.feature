Feature: Vocabulary versions and lifecycle transitions

  @AC_SIMPL-18173_AC1 @AC_SIMPL-18187_AC2 @AC_SIMPL-18190_AC1 @AC_SIMPL-18191_AC1 @AC_SIMPL-18196_AC1 @D4 @D5 @D7 @D25 @D26 @D27 @D28 @D160
  Scenario: A new version is ACTIVE and deprecates every older ACTIVE version
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And I record timestamps for vocabulary "A" and versions "-"
    And the next UTC second starts
    When I create a new version of vocabulary "A" with description "Version two" and changelog "Second version." and valid content
    Then the response status is "201"
    And the response field "version" is the integer "2"
    And the response field "status" is "ACTIVE"
    And the response field "description" is "Version two"
    And the response field "createdBy" is "ga-admin@example.com"
    And the response field "href" is "/vocabularies/{A}/versions/2"
    And the response field "latestVersionHref" is "/vocabularies/{A}/versions/2"
    And the response header "Location" is "/vocabularies/{A}/versions/2"
    And version "1" of vocabulary "A" has status "DEPRECATED"
    And version "2" of vocabulary "A" has status "ACTIVE"
    And vocabulary "A" has status "ACTIVE"
    And the recorded vocabulary timestamp advanced for "A"
    And the last update date of version "1" equals the creation date of version "2" of vocabulary "A"

  @D3 @D4
  Scenario: Manual reactivation allows two ACTIVE versions and the next version deprecates both
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    And version "1" of vocabulary "A" has status "ACTIVE"
    When I create a new version of vocabulary "A" with description "Version three" and changelog "Third version." and valid content
    Then the response status is "201"
    And version "1" of vocabulary "A" has status "DEPRECATED"
    And version "2" of vocabulary "A" has status "DEPRECATED"
    And version "3" of vocabulary "A" has status "ACTIVE"

  @D3 @D208
  Scenario: Vocabulary deprecation does not rewrite version statuses
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    When I send "PATCH" to "/vocabularies/{A}" with JSON "{\"status\":\"DEPRECATED\"}" as "ga-admin"
    Then the response status is "200"
    And version "1" of vocabulary "A" has status "DEPRECATED"
    And version "2" of vocabulary "A" has status "ACTIVE"
    And vocabulary "A" has status "DEPRECATED"

  @D3 @D4
  Scenario: A new version of a DEPRECATED vocabulary leaves the vocabulary status unchanged
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has status "DEPRECATED"
    When I create a new version of vocabulary "A" with description "Version two" and changelog "Second version." and valid content
    Then the response status is "201"
    And vocabulary "A" has status "DEPRECATED"
    And version "2" of vocabulary "A" has status "ACTIVE"

  @D5
  Scenario: Latest means the highest version number even when that version is DEPRECATED
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    And version "2" of vocabulary "A" has status "DEPRECATED"
    When I send "GET" to "/vocabularies/{A}" as "ga-viewer"
    Then the response status is "200"
    And the response field "version" is the integer "2"
    And the response field "status" is "ACTIVE"
    And the response field "description" is "Version two"

  @AC_SIMPL-18175_AC1 @AC_SIMPL-18196_AC1 @D3 @D25 @D160
  Scenario: A vocabulary can be deprecated and reactivated
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And I record timestamps for vocabulary "A" and versions "-"
    When the next UTC second starts
    And I send "PATCH" to "/vocabularies/{A}" with JSON "{\"status\":\"DEPRECATED\"}" as "ga-admin"
    Then the response status is "200"
    And the response field "status" is "DEPRECATED"
    And the recorded vocabulary timestamp advanced for "A"
    When the next UTC second starts
    And I send "PATCH" to "/vocabularies/{A}" with JSON "{\"status\":\"ACTIVE\"}" as "ga-admin"
    Then the response status is "200"
    And the response field "status" is "ACTIVE"
    And the recorded vocabulary timestamp advanced for "A"

  @D4 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Requesting the current vocabulary status gets 409
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And I record timestamps for vocabulary "A" and versions "-"
    And the next UTC second starts
    When I send "PATCH" to "/vocabularies/{A}" with JSON "{\"status\":\"ACTIVE\"}" as "ga-admin"
    Then the response status is "409"
    And the problem type is "urn:problem-type:simpl:conflict"
    And the problem detail is "Vocabulary is already in status ACTIVE"
    And vocabulary "A" has status "ACTIVE"
    And the recorded timestamps are unchanged for vocabulary "A" and versions "-"

  @D4 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Requesting the current version status gets 409
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    And I record timestamps for vocabulary "A" and versions "1"
    And the next UTC second starts
    When I send "PATCH" to "/vocabularies/{A}/versions/1" with JSON "{\"status\":\"DEPRECATED\"}" as "ga-admin"
    Then the response status is "409"
    And the problem type is "urn:problem-type:simpl:conflict"
    And the problem detail is "Vocabulary version is already in status DEPRECATED"
    And version "1" of vocabulary "A" has status "DEPRECATED"
    And the recorded timestamps are unchanged for vocabulary "A" and versions "1"

  @D4 @D41 @D160
  Scenario: Manual version reactivation changes only that version and updates both last update dates
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    And I record timestamps for vocabulary "A" and versions "1|2"
    And the next UTC second starts
    When I send "PATCH" to "/vocabularies/{A}/versions/1" with JSON "{\"status\":\"ACTIVE\"}" as "ga-admin"
    Then the response status is "200"
    And the response field "status" is "ACTIVE"
    And version "2" of vocabulary "A" has status "ACTIVE"
    And the recorded timestamps advanced for vocabulary "A" and versions "1"
    And the recorded timestamp is unchanged for version "2" of vocabulary "A"

  @AC_SIMPL-18175_AC2 @D41 @D66 @D48 @negative @BLG-err-problem @API-45
  Scenario: Changing an unknown vocabulary status returns the fixed 404 problem
    Given I am authenticated as "ga-admin"
    When I send "PATCH" to "/vocabularies/{Missing}" with JSON "{\"status\":\"DEPRECATED\"}" as "ga-admin"
    Then the response status is "404"
    And the problem type is "urn:problem-type:belgif:resourceNotFound"
    And the problem detail is "Vocabulary with name '{Missing}' was not found."
    And the problem has one issue with in "path" and name "vocabularyName"

  @AC_SIMPL-18175_AC3 @D4 @D37 @D48 @negative @BLG-err-problem @API-45
  Scenario: An unsupported vocabulary status is rejected without a change
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send "PATCH" to "/vocabularies/{A}" with JSON "{\"status\":\"OBSOLETE\"}" as "ga-admin"
    Then the response status is "400"
    And the problem has one issue with in "body" and name "status"
    And vocabulary "A" has status "ACTIVE"

  @AC_SIMPL-18166_AC2 @D41 @D55 @D66 @D204 @D48 @negative @BLG-err-problem @API-45
  Scenario: An unknown version returns its fixed 404 text
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send "GET" to "/vocabularies/{A}/versions/99" as "ga-viewer"
    Then the response status is "404"
    And the problem detail is "Version 99 of vocabulary '{A}' was not found."
    And the problem has one issue with in "path" and name "version"

  @D49 @D91 @D112 @D116 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: Invalid path names and version integers get 400
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "<path>" as "ga-viewer"
    Then the response status is "400"
    And the problem has one issue with in "path" and name "<issue>"
    Examples:
      | path                                      | issue         |
      | /vocabularies/lowerCase                   | vocabularyName |
      | /vocabularies/ValidName/versions/0        | version       |
      | /vocabularies/ValidName/versions/2.0      | version       |
      | /vocabularies/ValidName/versions/+2       | version       |
      | /vocabularies/ValidName/versions/2147483648 | version     |

  @D54 @D48 @negative @BLG-err-problem @API-45
  Scenario: Vocabulary paths match the stored name case exactly
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send "GET" to "/vocabularies/{upper:A}" as "ga-viewer"
    Then the response status is "404"
    And the problem detail is "Vocabulary with name '{upper:A}' was not found."

  @AC_SIMPL-18173_AC2 @D8 @D37 @D48 @negative @BLG-err-problem @API-45
  Scenario: Invalid new version data leaves the existing version unchanged
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send multipart "POST" to "/vocabularies/{A}/versions" as "ga-admin" with fields
      | field         | value             |
      | changelog     | Second version.   |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "description"
    And vocabulary "A" has only versions "1"
    And version "1" of vocabulary "A" has status "ACTIVE"

  @AC_SIMPL-18173_AC3 @D51 @D66 @D48 @negative @BLG-err-problem @API-45
  Scenario: Creating a version for an unknown vocabulary returns 404
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/vocabularies/{Missing}/versions" as "ga-admin" with fields
      | field         | value             |
      | description   | A description     |
      | changelog     | Initial version.  |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "404"
    And the problem detail is "Vocabulary with name '{Missing}' was not found."

  @AC_SIMPL-18173_AC4 @D16 @D17 @D46 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: A viewer cannot create a version
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send multipart "POST" to "/vocabularies/{A}/versions" as "ga-viewer" with fields
      | field         | value             |
      | description   | A description     |
      | changelog     | Second version.   |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "403"
    And the problem type is "urn:problem-type:simpl:forbidden"
    And the problem title is "Forbidden"
    And vocabulary "A" has only versions "1"

  @AC_SIMPL-18173_AC5 @D16 @D17 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: An anonymous client cannot create a version
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send multipart "POST" to "/vocabularies/{A}/versions" as "none" with fields
      | field         | value             |
      | description   | A description     |
      | changelog     | Second version.   |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "401"
    And the problem type is "urn:problem-type:simpl:unauthorized"
    And the problem title is "Unauthorized"
    And vocabulary "A" has only versions "1"

  @AC_SIMPL-18173_AC6 @D15 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: An unsupported new version media type gets 415
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send "POST" to "/vocabularies/{A}/versions" with content type "application/json" and body "{}" as "ga-admin"
    Then the response status is "415"
    And the problem type is "urn:problem-type:simpl:unsupportedMediaType"
    And vocabulary "A" has only versions "1"

  @AC_SIMPL-18190_AC2 @D7 @D8 @D52 @D48 @negative @BLG-err-problem @API-45
  Scenario: A manual version form field is rejected and no version is created
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send multipart "POST" to "/vocabularies/{A}/versions" as "ga-admin" with fields
      | field         | value             |
      | version       | 7                 |
      | description   | A description     |
      | changelog     | Second version.   |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "version"
    And vocabulary "A" has only versions "1"

  @D8 @D46 @D48 @D51 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Resubmitting identical content and a trimmed description gets 409
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I resubmit the latest version of vocabulary "A" with description "  Version one  " and changelog "A different changelog."
    Then the response status is "409"
    And the problem type is "urn:problem-type:simpl:conflict"
    And the problem detail is "Version 1 of vocabulary '{A}' already has this content and description."
    And vocabulary "A" has only versions "1"
    And version "1" of vocabulary "A" has status "ACTIVE"

  @D33 @D46
  Scenario: A description-only change creates a new version
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I create a new version of vocabulary "A" with only the description "Version two" changed
    Then the response status is "201"
    And the response field "version" is the integer "2"
    And vocabulary "A" has only versions "1|2"

  @D43 @D82 @D119
  Scenario: Four overlapping version creations receive distinct sequential numbers
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I create "4" new versions of vocabulary "A" in parallel
    Then all parallel responses have status "201"
    And the parallel version numbers are "2|3|4|5"
    And the parallel Location headers are distinct
    When I send "GET" to "/vocabularies/{A}/versions?pageSize=100" as "ga-viewer"
    Then the version numbers are "5|4|3|2|1"
    And version "5" of vocabulary "A" has status "ACTIVE"
    And version "4" of vocabulary "A" has status "DEPRECATED"
    And version "3" of vocabulary "A" has status "DEPRECATED"
    And version "2" of vocabulary "A" has status "DEPRECATED"
    And version "1" of vocabulary "A" has status "DEPRECATED"

  @D43 @D82
  Scenario: Overlapping creations of one case-insensitive name store only one vocabulary
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" twice in parallel with different name case
    Then the parallel response statuses are "201|409"
    And only one vocabulary "A" is stored

  @D4 @D43 @D82
  Scenario: Overlapping identical status patches produce 200 and 409
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I patch vocabulary "A" to status "DEPRECATED" twice in parallel
    Then the parallel response statuses are "200|409"
    And vocabulary "A" has status "DEPRECATED"

  @D46
  Scenario: Changed versions are not stopped by a service call-rate limit
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I create "5" changed versions of vocabulary "A" sequentially
    Then the response status is "201"
    And vocabulary "A" has only versions "1|2|3|4|5|6"

  @Q2 @NFR-04 @D92 @D170 @D44 @D48 @negative @BLG-err-problem @API-45
  Scenario: A fifth overlapping upload gets 503 before its body is read
    Given I am authenticated as "ga-admin"
    When four upload slots are occupied and I send a fifth create request
    Then the response status is "503"
    And the problem type is "urn:problem-type:belgif:serviceUnavailable"
    And the problem detail is "Too many uploads in progress. Retry later."
    And the response header "Retry-After" is "5"

  @D170 @D17 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Authentication precedes the upload-slot limit
    Given I am not authenticated
    When four upload slots are occupied and I send a fifth create request as "none"
    Then the response status is "401"
    And the problem type is "urn:problem-type:simpl:unauthorized"

  @D170 @D16 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Role checking precedes the upload-slot limit
    Given I am authenticated as "ga-viewer"
    When four upload slots are occupied and I send a fifth create request as "ga-viewer"
    Then the response status is "403"
    And the problem type is "urn:problem-type:simpl:forbidden"

  @D170 @D63 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Accept negotiation precedes the upload-slot limit
    Given I am authenticated as "ga-admin"
    And the Accept header is "text/turtle"
    When four upload slots are occupied and I send a fifth create request
    Then the response status is "406"
    And the problem type is "urn:problem-type:simpl:notAcceptable"

  @D170 @D51 @D15 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Media type validation precedes the upload-slot limit
    Given I am authenticated as "ga-admin"
    When four upload slots are occupied and I send a fifth JSON create request
    Then the response status is "415"
    And the problem type is "urn:problem-type:simpl:unsupportedMediaType"

  @D170 @D169 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: A declared request size above 6 MB precedes the upload-slot limit
    Given I am authenticated as "ga-admin"
    When four upload slots are occupied and I send an over-6 MB fifth create request
    Then the response status is "413"
    And the problem type is "urn:problem-type:simpl:payloadTooLarge"
    And the problem has no issues
