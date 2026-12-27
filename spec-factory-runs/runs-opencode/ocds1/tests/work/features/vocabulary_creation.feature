Feature: Create and retrieve vocabularies through the API

  @AC_SIMPL-18170_AC1 @AC_SIMPL-18187_AC1 @AC_SIMPL-18186_AC1 @AC_SIMPL-18196_AC1 @D3 @D6 @D7 @D10 @D25 @D26 @D27 @D28 @D39 @D58 @D110
  Scenario: A valid creation publishes version 1 with its creator and identifiers
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with description "Initial description" and changelog "Initial version." and valid content
    Then the response status is "201"
    And the response content type is "application/json"
    And the response field "name" is "{A}"
    And the response field "version" is the integer "1"
    And the response field "description" is "Initial description"
    And the response field "changelog" is "Initial version."
    And the response field "status" is "ACTIVE"
    And the response field "createdBy" is "ga-admin@example.com"
    And the response field "href" is "/vocabularies/{A}/versions/1"
    And the response field "latestVersionHref" is "/vocabularies/{A}/versions/1"
    And the response field "contentHref" is "{contentBase}/content/{A}/versions/1"
    And the response field "creationDate" is a UTC timestamp
    And the response field "lastUpdateDate" is a UTC timestamp
    And the response field "validationWarnings" is an empty array
    And the response header "Location" is "/vocabularies/{A}/versions/1"

  @AC_SIMPL-18170_AC2 @D3 @D5 @D25 @D28
  Scenario: Reading a created vocabulary returns version 1 and its vocabulary status
    Given a vocabulary "A" with description "Initial description" and changelog "Initial version."
    When I send "GET" to "/vocabularies/{A}" as "ga-viewer"
    Then the response status is "200"
    And the response field "name" is "{A}"
    And the response field "version" is the integer "1"
    And the response field "description" is "Initial description"
    And the response field "status" is "ACTIVE"
    And the response field "createdBy" is "ga-admin@example.com"
    And the response field "href" is "/vocabularies/{A}"
    And the response field "contentHref" is "{contentBase}/content/{A}"

  @AC_SIMPL-18170_AC3 @D8 @D37 @D48 @negative @BLG-err-problem @API-45
  Scenario: A missing description is rejected and nothing is stored
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {A}               |
      | changelog     | Initial version.  |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "400"
    And the problem type is "urn:problem-type:belgif:badRequest"
    And the problem has one issue with in "body" and name "description"
    And vocabulary "A" is absent from the list

  @AC_SIMPL-18170_AC3 @D8 @D32 @D37 @D48 @negative @BLG-err-problem @API-45
  Scenario: A missing changelog is rejected and nothing is stored
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {A}               |
      | description   | A description     |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "changelog"
    And vocabulary "A" is absent from the list

  @D15 @D48 @D51 @negative @BLG-err-problem @API-45 @API-46
  Scenario: A JSON request to the multipart creation operation gets 415
    Given I am authenticated as "ga-admin"
    When I send "POST" to "/vocabularies" with content type "application/json" and body "{}" as "ga-admin"
    Then the response status is "415"
    And the problem type is "urn:problem-type:simpl:unsupportedMediaType"
    And the problem title is "Unsupported Media Type"

  @D15 @D116 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: A vocabulary file part with a non-Turtle media type gets 415
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {A}               |
      | description   | A description     |
      | changelog     | Initial version.  |
      | vocabularyFile | media:application/json:fixture:valid.ttl |
    Then the response status is "415"
    And the problem type is "urn:problem-type:simpl:unsupportedMediaType"
    And vocabulary "A" is absent from the list

  @AC_SIMPL-18170_AC3 @D8 @D15 @D37 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: A duplicate vocabulary name gets 409 before content validation
    Given a vocabulary "A" with description "Initial description" and changelog "Initial version."
    When I send multipart "POST" to "/vocabularies" as "ga-admin" with fields
      | field         | value                  |
      | name          | {A}                    |
      | description   | Duplicate              |
      | changelog     | Initial version.       |
      | vocabularyFile | not valid Turtle [[[  |
    Then the response status is "409"
    And the problem type is "urn:problem-type:simpl:conflict"
    And the problem detail is "Vocabulary with name '{A}' already exists."
    And vocabulary "A" has only versions "1"

  @D37 @D43 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Vocabulary names are unique case-insensitively
    Given a vocabulary "A" with description "Initial description" and changelog "Initial version."
    When I send multipart "POST" to "/vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {upper:A}         |
      | description   | Duplicate         |
      | changelog     | Initial version.  |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "409"
    And the problem type is "urn:problem-type:simpl:conflict"
    And vocabulary "A" has only versions "1"

  @D8 @D52 @D48 @negative @BLG-err-problem @API-45
  Scenario: An unknown form field is rejected and nothing is stored
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {A}               |
      | description   | A description     |
      | changelog     | Initial version.  |
      | unexpected    | value             |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "unexpected"
    And vocabulary "A" is absent from the list

  @D52 @D138 @D195 @D48 @negative @BLG-err-problem @API-45
  Scenario: A single-valued form field sent twice gets one issue
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {A}               |
      | description   | First             |
      | description   | Second            |
      | changelog     | Initial version.  |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "description"
    And vocabulary "A" is absent from the list

  @D70 @D121
  Scenario: A multipart part with an empty name is ignored
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/vocabularies" as "ga-admin" with fields
      | field         | value             |
      |               | ignored           |
      | name          | {A}               |
      | description   | A description     |
      | changelog     | Initial version.  |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "201"
    And the response field "name" is "{A}"

  @Q2 @NFR-04 @D15 @D76 @D169 @D71
  Scenario: A vocabulary file at exactly 5 MB is accepted
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/vocabularies" as "ga-admin" with fields
      | field         | value                |
      | name          | {A}                  |
      | description   | Large vocabulary     |
      | changelog     | Initial version.     |
      | vocabularyFile | turtle:5242880       |
    Then the response status is "201"
    And the response took at most "30" seconds

  @Q2 @NFR-04 @D8 @D15 @D76 @D169 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: A vocabulary file above 5 MB gets 413 and nothing is stored
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/vocabularies" as "ga-admin" with fields
      | field         | value                |
      | name          | {A}                  |
      | description   | Large vocabulary     |
      | changelog     | Initial version.     |
      | vocabularyFile | turtle:5242881       |
    Then the response status is "413"
    And the problem type is "urn:problem-type:simpl:payloadTooLarge"
    And the problem has one issue with in "body" and name "vocabularyFile"
    And vocabulary "A" is absent from the list

  @Q2 @NFR-04 @D76 @D169 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: A multipart request above 6 MB gets 413 without issues
    Given I am authenticated as "ga-admin"
    When I send a multipart request with 65 parts and a body over 6 MB to "/vocabularies" as "ga-admin"
    Then the response status is "413"
    And the problem type is "urn:problem-type:simpl:payloadTooLarge"
    And the problem has no issues

  @Q2 @NFR-04 @D76 @D169 @D48 @negative @BLG-err-problem @API-45
  Scenario: A multipart request at exactly 6 MB reaches shape validation rather than the size error
    Given I am authenticated as "ga-admin"
    When I send a multipart request of exactly "6291456" bytes to "/vocabularies" as "ga-admin"
    Then the response status is "400"
    And the problem has an issue with in "body" and name "padding"

  @Q2 @NFR-04 @D110 @D169 @D48 @negative @BLG-err-problem @API-45
  Scenario: More than 64 multipart parts gets 400
    Given I am authenticated as "ga-admin"
    When I send a multipart request with "65" parts to "/vocabularies" as "ga-admin"
    Then the response status is "400"
    And the problem has one issue with in "body" and name "body"

  @Q2 @NFR-04 @D110 @D169 @D48 @negative @BLG-err-problem @API-45
  Scenario: Exactly 64 multipart parts reaches request validation rather than the part-count error
    Given I am authenticated as "ga-admin"
    When I send a multipart request with "64" parts to "/vocabularies" as "ga-admin"
    Then the response status is "400"
    And the problem has an issue with in "body" and name "part0"

  @Q2 @NFR-04 @D37
  Scenario Outline: Accepted vocabulary name length limits
    Given I am authenticated as "ga-admin"
    When I create a vocabulary with a name of length "<length>"
    Then the response status is "201"
    Examples:
      | length |
      | 3      |
      | 64     |

  @Q2 @NFR-04 @D37 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: Rejected vocabulary name length limits
    Given I am authenticated as "ga-admin"
    When I create a vocabulary with a name of length "<length>"
    Then the response status is "400"
    And the problem has one issue with in "body" and name "name"
    Examples:
      | length |
      | 2      |
      | 65     |

  @Q2 @NFR-04 @D37
  Scenario Outline: Description and changelog boundary lengths are accepted
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with a description of length "<description>" and a changelog of length "<changelog>"
    Then the response status is "201"
    Examples:
      | description | changelog |
      | 1           | 1         |
      | 1000        | 1000      |

  @Q2 @NFR-04 @D37 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: Invalid description and changelog lengths are rejected
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with a description of length "<description>" and a changelog of length "<changelog>"
    Then the response status is "400"
    Examples:
      | description | changelog |
      | 1001        | 1000      |
      | 1000        | 1001      |
      | 0           | 10        |
      | 10          | 0         |

  @Q2 @NFR-04 @D37
  Scenario Outline: Padded description and changelog boundaries are measured after trimming
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with padded description length "<description>" and padded changelog length "<changelog>"
    Then the response status is "201"
    Examples:
      | description | changelog |
      | 1           | 1         |
      | 1000        | 1000      |

  @D37 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: Whitespace-only required metadata is rejected after trimming
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with whitespace-only "<field>"
    Then the response status is "400"
    And the problem has one issue with in "body" and name "<field>"
    Examples:
      | field       |
      | description |
      | changelog   |

  @D37 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: Invalid vocabulary name patterns are rejected
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | <name>            |
      | description   | A description     |
      | changelog     | Initial version.  |
      | vocabularyFile | fixture:valid.ttl |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "name"
    Examples:
      | name          |
      | lowerCase     |
      | Invalid_Name  |
      | 1Invalid      |

  @D27 @wip
  Scenario: Creator falls back to preferred_username when the token has no email claim
    Given a token whose email claim is absent and preferred_username is "username-{run}"
    When I create vocabulary "A" with description "Initial description" and changelog "Initial version." and valid content
    Then the response status is "201"
    And the response field "createdBy" is "username-{run}"
