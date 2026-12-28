Feature: Enforce decided request and upload limits

  @D37 @Q2 @NFR-04
  Scenario: The minimum three-character name boundary can be created
    Given I am authenticated as "ga-admin"
    When I create a vocabulary with a unique three-character name
    Then the response status is 201
    And the response JSON field "name" is "{shortName}"
    And the response JSON field "version" is 1

  @D37 @Q2 @NFR-04
  Scenario: Single-character description and changelog values are accepted
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value       |
      | name        | Vocab{run}  |
      | description | x           |
      | changelog   | y           |
    Then the response status is 201
    And the response JSON field "description" is "x"
    And the response JSON field "changelog" is "y"

  @D37 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario Outline: Blank or malformed names and blank text fields are rejected
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | <name>           |
      | description | <description>    |
      | changelog   | <changelog>      |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "<issue>"

    Examples:
      | name           | description | changelog        | issue       |
      | Ab             | Description | Initial version. | name        |
      | lower{run}     | Description | Initial version. | name        |
      | Bad_Name       | Description | Initial version. | name        |
      | Vocab{run}     |             | Initial version. | description |
      | Vocab{run}     | Description |                  | changelog   |

  @D37 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario: A changelog over 1000 characters is rejected and nothing is stored
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value           |
      | name        | Vocab{run}      |
      | description | Description     |
      | changelog   | {text1001}      |
    Then the response status is 400
    And the response has one issue in "body" named "changelog"
    And no vocabulary named Vocab{run} is listed

  @D15 @D71 @D76 @Q1 @Q2 @NFR-04
  Scenario: A vocabulary file exactly at 5 MB is accepted within the write budget
    Given I am authenticated as "ga-admin"
    And a Turtle file of 5242880 bytes
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Vocab{run}       |
      | description | Five MB exactly  |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response took at most 30.0 seconds
    When I download version 1 of "Vocab{run}"
    Then the response status is 200
    And the downloaded content equals the request file

  @D15 @D48 @D76 @D169 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario: A vocabulary file one byte over 5 MB gets 413 with a file issue
    Given I am authenticated as "ga-admin"
    And a Turtle file of 5242881 bytes
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Vocab{run}       |
      | description | Over five MB     |
      | changelog   | Initial version. |
    Then the response status is 413
    And the response is a problem with type "urn:problem-type:simpl:payloadTooLarge"
    And the response has one issue in "body" named "vocabularyFile"
    And no vocabulary named Vocab{run} is listed

  @D76 @D121 @D169 @Q2 @NFR-04
  Scenario: A multipart request exactly at 6 MB is accepted
    Given I am authenticated as "ga-admin"
    When I send a multipart create of 6291456 bytes for "Vocab{run}" with 0 additional empty-name parts
    Then the response status is 201
    And the response JSON field "name" is "Vocab{run}"

  @D48 @D76 @D169 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario: A multipart request one byte over 6 MB gets 413 without issues
    Given I am authenticated as "ga-admin"
    When I send a multipart create of 6291457 bytes for "Vocab{run}" with 0 additional empty-name parts
    Then the response status is 413
    And the response is a problem with type "urn:problem-type:simpl:payloadTooLarge"
    And the response has 0 issues
    And no vocabulary named Vocab{run} is listed

  @D51 @D76 @D169 @negative @BLG-err-problem
  Scenario: Whole-request size is checked before the multipart part count
    Given I am authenticated as "ga-admin"
    When I send a multipart create of 6291457 bytes for "Vocab{run}" with 65 additional empty-name parts
    Then the response status is 413
    And the response is a problem with type "urn:problem-type:simpl:payloadTooLarge"
    And the response has 0 issues

  @D121 @D169 @Q2 @NFR-04
  Scenario: Exactly 64 multipart parts are accepted and empty-name parts are ignored
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields and 60 additional empty-name parts:
      | field       | value            |
      | name        | Vocab{run}       |
      | description | Sixty-four parts |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response JSON field "name" is "Vocab{run}"

  @D52 @D169 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario: More than 64 parts returns one body issue before unknown-field checks
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields and 60 additional empty-name parts:
      | field       | value            |
      | name        | Vocab{run}       |
      | description | Sixty-five parts |
      | changelog   | Initial version. |
      | unknown     | value            |
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has 1 issues
    And the response has one issue in "body" named "body"
    And no vocabulary named Vocab{run} is listed

  @D37 @D52 @D76 @D169 @negative @BLG-err-problem
  Scenario Outline: Large non-file parts inside 6 MB get shape errors rather than 413
    Given I am authenticated as "ga-admin"
    When I send create with field "<field>" containing 5500000 bytes
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "<field>"
    And no vocabulary named Vocab{run} is listed

    Examples:
      | field       |
      | description |
      | unknown     |

  @D92 @D119 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario: A fifth simultaneous large upload gets the decided 503
    Given I am authenticated as "ga-admin"
    When I send 5 parallel large create requests
    Then exactly one parallel response has status 503
    And the parallel 503 response has the upload slot problem

  @D110 @D150 @Q2 @NFR-04
  Scenario: A JSON body exactly at 1 MB is accepted
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    And a JSON status body of 1048576 bytes for status "DEPRECATED"
    When I send "PATCH" to "/vocabularies/Vocab{run}" with the prepared raw body
    Then the response status is 200
    And the response JSON field "status" is "DEPRECATED"

  @D48 @D110 @D150 @Q2 @NFR-04 @negative @BLG-err-problem
  Scenario: A JSON body one byte over 1 MB gets the decided 413
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    And a JSON status body of 1048577 bytes for status "DEPRECATED"
    When I send "PATCH" to "/vocabularies/Vocab{run}" with the prepared raw body
    Then the response status is 413
    And the response is a problem with type "urn:problem-type:simpl:payloadTooLarge"
    And the response problem detail is "The request body is larger than 1 MB."
    And the response has 0 issues
    And vocabulary "Vocab{run}" has vocabulary status "ACTIVE"

  @D52 @D51 @OWA-API3 @negative @BLG-err-problem
  Scenario: A server-managed JSON property is rejected and does not change status
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    When I send "PATCH" to "/vocabularies/Vocab{run}" with JSON:
      """
      {"status": "DEPRECATED", "createdBy": "attacker@example.org"}
      """
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "createdBy"
    And vocabulary "Vocab{run}" has vocabulary status "ACTIVE"

  @D91 @D112 @D182 @D203 @negative @BLG-err-problem
  Scenario Outline: JSON integers reject fractions, exponents and values outside int32
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/vocabularies/searches" with JSON:
      """
      {"items": [{"name": "Vocab{run}", "version": <version>}]}
      """
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "body" named "items[0].version"

    Examples:
      | version    |
      | 2.0        |
      | 1e1        |
      | 2147483648 |
