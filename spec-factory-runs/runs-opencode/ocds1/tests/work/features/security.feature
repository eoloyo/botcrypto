Feature: Authentication, authorization, routing and HTTP negotiation

  @AC_SIMPL-18196_AC3 @AC_SIMPL-18196_AC4 @D16 @E1 @D197 @D17 @D84 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario Outline: Every secured operation rejects a missing token before other checks
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And an external vocabulary "E" with namespace "https://example.com/{run}/security#"
    When I send operation "<method>" to "<path>" with optional JSON "-" as "none"
    Then the response status is "401"
    And the problem type is "urn:problem-type:simpl:unauthorized"
    And the problem title is "Unauthorized"
    Examples:
      | method | path                                               |
      | GET    | /vocabularies                                      |
      | POST   | /vocabularies                                      |
      | POST   | /vocabularies/searches                             |
      | GET    | /vocabularies/{A}                                  |
      | PATCH  | /vocabularies/{A}                                  |
      | GET    | /vocabularies/{A}/versions                         |
      | POST   | /vocabularies/{A}/versions                         |
      | GET    | /vocabularies/{A}/versions/1                       |
      | PATCH  | /vocabularies/{A}/versions/1                       |
      | GET    | /content/{A}                                       |
      | GET    | /content/{A}/versions/1                            |
      | GET    | /external-vocabularies                             |
      | POST   | /external-vocabularies                             |
      | POST   | /external-vocabulary/searches                      |
      | POST   | /external-vocabularies/content                     |
      | GET    | /external-vocabularies/{E}/content                 |
      | GET    | /external-vocabularies/{E}                         |
      | DELETE | /external-vocabularies/{E}                         |

  @AC_SIMPL-18196_AC2 @AC_SIMPL-18196_AC4 @D16 @E1 @D197 @D17 @D84 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario Outline: Every secured operation rejects a token with neither role
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And an external vocabulary "E" with namespace "https://example.com/{run}/security#"
    When I send operation "<method>" to "<path>" with optional JSON "-" as "ga-norole"
    Then the response status is "403"
    And the problem type is "urn:problem-type:simpl:forbidden"
    And the problem title is "Forbidden"
    Examples:
      | method | path                                               |
      | GET    | /vocabularies                                      |
      | POST   | /vocabularies                                      |
      | POST   | /vocabularies/searches                             |
      | GET    | /vocabularies/{A}                                  |
      | PATCH  | /vocabularies/{A}                                  |
      | GET    | /vocabularies/{A}/versions                         |
      | POST   | /vocabularies/{A}/versions                         |
      | GET    | /vocabularies/{A}/versions/1                       |
      | PATCH  | /vocabularies/{A}/versions/1                       |
      | GET    | /content/{A}                                       |
      | GET    | /content/{A}/versions/1                            |
      | GET    | /external-vocabularies                             |
      | POST   | /external-vocabularies                             |
      | POST   | /external-vocabulary/searches                      |
      | POST   | /external-vocabularies/content                     |
      | GET    | /external-vocabularies/{E}/content                 |
      | GET    | /external-vocabularies/{E}                         |
      | DELETE | /external-vocabularies/{E}                         |

  @AC_SIMPL-18196_AC1 @AC_SIMPL-18196_AC4 @D16 @E1 @D40
  Scenario Outline: A viewer can use every read-only operation
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And an external vocabulary "E" with namespace "https://example.com/{run}/security#"
    When I send operation "<method>" to "<path>" with optional JSON "<json>" as "ga-viewer"
    Then the response status is "200"
    Examples:
      | method | path                           | json |
      | GET    | /vocabularies                  | -    |
      | GET    | /vocabularies/{A}              | -    |
      | GET    | /vocabularies/{A}/versions     | -    |
      | GET    | /vocabularies/{A}/versions/1   | -    |
      | GET    | /content/{A}                   | -    |
      | GET    | /content/{A}/versions/1        | -    |
      | GET    | /external-vocabularies         | -    |
      | GET    | /external-vocabularies/{E}     | -    |
      | GET    | /external-vocabularies/{E}/content | - |
      | POST   | /vocabularies/searches         | {"items":[{"name":"{A}"}]} |
      | POST   | /external-vocabulary/searches  | {"namespaceUri":"https://example.com/{run}/security#"} |
      | POST   | /external-vocabularies/content | {"namespaceUri":"https://example.com/{run}/security#"} |

  @D16 @D17 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario Outline: A viewer cannot use any write operation
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And an external vocabulary "E" with namespace "https://example.com/{run}/security#"
    When I send operation "<method>" to "<path>" with optional JSON "-" as "ga-viewer"
    Then the response status is "403"
    And the problem type is "urn:problem-type:simpl:forbidden"
    Examples:
      | method | path                                   |
      | POST   | /vocabularies                          |
      | POST   | /vocabularies/{A}/versions             |
      | PATCH  | /vocabularies/{A}                      |
      | PATCH  | /vocabularies/{A}/versions/1           |
      | POST   | /external-vocabularies                 |
      | DELETE | /external-vocabularies/{E}             |

  @D17 @D132 @E5 @E7 @OWT-A07 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: A token without the required audience gets 401
    Given I am authenticated as "ga-admin"
    When I get a token for "ga-admin" from client "TOKEN_CLIENT_NOAUD" and URL "TOKEN_URL"
    And I send "GET" to "/vocabularies" as "ga-admin"
    Then the response status is "401"
    And the problem type is "urn:problem-type:simpl:unauthorized"

  @D17 @D132 @E5 @E7 @OWT-A07 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: A token from the wrong issuer gets 401
    Given I am authenticated as "ga-admin"
    When I get a token for "ga-admin" from client "TOKEN_CLIENT" and URL "TOKEN_URL_OTHER"
    And I send "GET" to "/vocabularies" as "ga-admin"
    Then the response status is "401"
    And the problem type is "urn:problem-type:simpl:unauthorized"

  @D17 @D132 @E8 @OWT-A07 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: An expired short-lived token gets 401
    Given I am authenticated as "ga-admin"
    When I get a short-lived token for "ga-admin" and wait for it to expire
    And I send "GET" to "/vocabularies" as "ga-admin"
    Then the response status is "401"
    And the problem type is "urn:problem-type:simpl:unauthorized"

  @D17 @D132 @wip @OWT-A07 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: A token that is not valid yet gets 401
    Given I am authenticated as "ga-admin"
    When I get a token for "ga-admin" with not-before 60 seconds in the future
    And I send "GET" to "/vocabularies" as "ga-admin"
    Then the response status is "401"
    And the problem type is "urn:problem-type:simpl:unauthorized"

  @D17 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: An invalid bearer token gets 401
    Given I am authenticated as "ga-admin"
    When I send "GET" to "/vocabularies" as "invalid"
    Then the response status is "401"
    And the problem type is "urn:problem-type:simpl:unauthorized"
    And the problem title is "Unauthorized"

  @D17 @D44 @NFR-07 @MACH-08
  Scenario: Health needs no token and reports UP when dependencies are available
    Given I am not authenticated
    When I send "GET" to "/health" as "none"
    Then the response status is "200"
    And the response content type is "application/json"
    And the response field "status" is "UP"

  @D21 @D149 @D48 @negative @BLG-err-problem @API-45
  Scenario: Health rejects an unknown query parameter
    Given I am not authenticated
    When I send "GET" to "/health?unknown=value" as "none"
    Then the response status is "400"
    And the problem has one issue with in "query" and name "unknown"

  @D67 @D84 @D155 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: An unknown path gives 401 without a token
    Given I am not authenticated
    When I send "GET" to "/not-a-real-operation" as "none"
    Then the response status is "401"
    And the problem type is "urn:problem-type:simpl:unauthorized"

  @D67 @D84 @D155 @D48 @negative @BLG-err-problem @API-45
  Scenario: An unknown path gives 404 with a token
    Given I am authenticated as "ga-admin"
    When I send "GET" to "/not-a-real-operation" as "ga-admin"
    Then the response status is "404"
    And the response content type is "application/problem+json"

  @D67 @D155 @OWT-A02 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Actuator paths are not exposed on the API port without a token
    Given I am not authenticated
    When I send "GET" to "/actuator/prometheus" as "none"
    Then the response status is "401"
    And the problem type is "urn:problem-type:simpl:unauthorized"

  @D67 @D155 @OWT-A02 @D48 @negative @BLG-err-problem @API-45
  Scenario: Actuator paths are not exposed on the API port with a token
    Given I am authenticated as "ga-admin"
    When I send "GET" to "/actuator/prometheus" as "ga-admin"
    Then the response status is "404"
    And the response content type is "application/problem+json"

  @D67 @D126 @D139 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: A known undeclared method gets 405 and Allow before authentication
    Given I am authenticated as "ga-admin"
    When I send "<method>" to "/vocabularies" as "<user>"
    Then the response status is "405"
    And the response content type is "application/problem+json"
    And the response field "status" is the integer "405"
    And the response header "Allow" is present
    Examples:
      | method | user     |
      | PUT    | none     |
      | PUT    | ga-admin |
      | HEAD   | none     |
      | OPTIONS | ga-admin |

  @D67 @D172 @D48 @negative @BLG-err-problem @API-45
  Scenario: An unknown method gets 405 on an unknown path without Allow
    Given I am not authenticated
    When I send "QUERY" to "/not-a-real-operation" as "none"
    Then the response status is "405"
    And the response content type is "application/problem+json"
    And the response field "status" is the integer "405"
    And the response header "Allow" is absent

  @D67 @D172 @D178 @D48 @negative @BLG-err-problem @API-45
  Scenario: An unknown method gets 405 with Allow on a declared path
    Given I am not authenticated
    When I send "QUERY" to "/vocabularies" as "none"
    Then the response status is "405"
    And the response content type is "application/problem+json"
    And the response field "status" is the integer "405"
    And the response header "Allow" is present

  @D67 @D172 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario Outline: HEAD and OPTIONS on an unknown path follow unknown-path authentication
    Given I am authenticated as "ga-admin"
    When I send "<method>" to "/not-a-real-operation" as "<user>"
    Then the response status is "<status>"
    And the response content type is "application/problem+json"
    And the response field "status" is the integer "<status>"
    Examples:
      | method  | user     | status |
      | HEAD    | none     | 401    |
      | HEAD    | ga-admin | 404    |
      | OPTIONS | none     | 401    |
      | OPTIONS | ga-admin | 404    |

  @D67 @D166 @D178 @D48 @negative @BLG-err-problem @API-45
  Scenario: TRACE gets 405 and Allow
    Given I am not authenticated
    When I send "TRACE" to "/vocabularies" as "none"
    Then the response status is "405"
    And the response content type is "application/problem+json"
    And the response field "status" is the integer "405"
    And the response header "Allow" is present

  @D122 @D158 @D48 @negative @BLG-err-problem @API-45
  Scenario: A malformed HTTP request gets a problem 400
    Given I am not authenticated
    When I send a malformed HTTP request
    Then the response status is "400"
    And the response content type is "application/problem+json"
    And the response field "status" is the integer "400"
    And the problem type is "urn:problem-type:belgif:badRequest"

  @D77 @D133 @D139 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: Fixed paths win over path parameters and undeclared methods get 405
    Given I am authenticated as "ga-admin"
    When I send "GET" to "<path>" as "ga-admin"
    Then the response status is "405"
    And the response content type is "application/problem+json"
    And the response field "status" is the integer "405"
    And the response header "Allow" is present
    Examples:
      | path                              |
      | /vocabularies/searches            |
      | /external-vocabularies/content    |

  @D67 @D126 @D139 @D48 @negative @BLG-err-problem @API-45
  Scenario Outline: HEAD and OPTIONS get 405 on other declared paths
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And an external vocabulary "E" with namespace "https://example.com/{run}/methods#"
    When I send "<method>" to "<path>" as "ga-admin"
    Then the response status is "405"
    And the response content type is "application/problem+json"
    And the response field "status" is the integer "405"
    And the response header "Allow" is present
    Examples:
      | method  | path                                 |
      | HEAD    | /vocabularies/{A}/versions           |
      | OPTIONS | /vocabularies/{A}/versions           |
      | HEAD    | /content/{A}                           |
      | OPTIONS | /content/{A}                           |
      | HEAD    | /external-vocabularies                 |
      | OPTIONS | /external-vocabularies                 |
      | HEAD    | /external-vocabularies/{E}             |
      | OPTIONS | /external-vocabularies/{E}             |

  @D67 @D158 @D48 @negative @BLG-err-problem @API-45
  Scenario: An encoded slash is refused before authentication
    Given I am not authenticated
    When I send "GET" to "/vocabularies%2F{A}" as "none"
    Then the response status is "400"
    And the problem type is "urn:problem-type:belgif:badRequest"
    And the problem has no issues

  @D67 @D158 @D48 @negative @BLG-err-problem @API-45
  Scenario: A control character in the path is refused before authentication
    Given I am not authenticated
    When I send a raw GET request with a control character in the path as "none"
    Then the response status is "400"
    And the response content type is "application/problem+json"
    And the response field "status" is the integer "400"
    And the problem type is "urn:problem-type:belgif:badRequest"
    And the problem has no issues

  @D67 @D158 @D48 @negative @BLG-err-problem @API-45
  Scenario: Bad URL encoding is refused before authentication
    Given I am not authenticated
    When I send a raw "GET" request to "/vocabularies/%ZZ" as "none"
    Then the response status is "400"
    And the response content type is "application/problem+json"
    And the response field "status" is the integer "400"
    And the problem type is "urn:problem-type:belgif:badRequest"
    And the problem has no issues

  @D158 @D48 @negative @BLG-err-problem @API-45
  Scenario: Too many query parameters get a server 400 without issues
    Given I am authenticated as "ga-admin"
    When I send too many query parameters as "ga-admin"
    Then the response status is "400"
    And the response content type is "application/problem+json"
    And the response field "status" is the integer "400"
    And the problem type is "urn:problem-type:belgif:badRequest"
    And the problem has no issues

  @D122 @D158 @D178 @D48 @negative @BLG-err-problem @API-45
  Scenario: An over-long URL gets 414 problem JSON
    Given I am authenticated as "ga-admin"
    When I send a GET request with a very long URL as "ga-admin"
    Then the response status is "414"
    And the response content type is "application/problem+json"
    And the response field "status" is the integer "414"

  @D122 @D158 @D178 @D48 @negative @BLG-err-problem @API-45
  Scenario: Over-large headers get 431 problem JSON
    Given I am authenticated as "ga-admin"
    When I send a GET request with a very large header as "ga-admin"
    Then the response status is "431"
    And the response content type is "application/problem+json"
    And the response field "status" is the integer "431"

  @D122 @D169 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: A multipart body above 7 MB gets a problem 413
    Given I am authenticated as "ga-admin"
    When I send a multipart request above 7 MB to "/vocabularies" as "ga-admin"
    Then the response status is "413"
    And the response content type is "application/problem+json"
    And the response field "status" is the integer "413"
    And the problem type is "urn:problem-type:simpl:payloadTooLarge"
    And the problem has no issues

  @D51 @D63 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: An unacceptable JSON response media type gets 406
    Given I am authenticated as "ga-viewer"
    And the Accept header is "text/turtle"
    When I send "GET" to "/vocabularies" as "ga-viewer"
    Then the response status is "406"
    And the problem type is "urn:problem-type:simpl:notAcceptable"
    And the problem title is "Not Acceptable"
    And the problem has no issues

  @D63 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: An unacceptable download media type gets 406
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And the Accept header is "application/json"
    When I send "GET" to "/content/{A}" as "ga-viewer"
    Then the response status is "406"
    And the problem type is "urn:problem-type:simpl:notAcceptable"

  @D63 @D70 @D127
  Scenario Outline: Accepted download media types return Turtle
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And the Accept header is "<accept>"
    When I send "GET" to "/content/{A}" as "ga-viewer"
    Then the response status is "200"
    And the download content type is exactly "text/turtle"
    Examples:
      | accept         |
      | text/turtle  |
      | application/* |
      | */*          |

  @D51 @D63 @D162 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Authentication precedes Accept negotiation
    Given I am not authenticated
    And the Accept header is "text/turtle"
    When I send "GET" to "/vocabularies" as "none"
    Then the response status is "401"
    And the problem type is "urn:problem-type:simpl:unauthorized"

  @D51 @D63 @D162 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Role checking precedes Accept negotiation
    Given I am authenticated as "ga-norole"
    And the Accept header is "text/turtle"
    When I send "GET" to "/vocabularies" as "ga-norole"
    Then the response status is "403"
    And the problem type is "urn:problem-type:simpl:forbidden"

  @D51 @D63 @D48 @negative @BLG-err-problem @API-45 @API-46
  Scenario: Accept negotiation precedes request media type validation
    Given I am authenticated as "ga-admin"
    And the Accept header is "text/turtle"
    When I send "POST" to "/vocabularies" with content type "application/json" and body "{}" as "ga-admin"
    Then the response status is "406"
    And the problem type is "urn:problem-type:simpl:notAcceptable"

  @D63 @D127 @D151
  Scenario Outline: Accepted wildcard and problem media types still return normal success types
    Given I am authenticated as "ga-viewer"
    And the Accept header is "<accept>"
    When I send "GET" to "/vocabularies" as "ga-viewer"
    Then the response status is "200"
    And the response content type is "application/json"
    Examples:
      | accept                   |
      | application/json         |
      | application/*            |
      | application/problem+json |
      | */*                      |

  @D52 @D51 @OWA-API3 @D48 @negative @BLG-err-problem @API-45
  Scenario: An unknown JSON property is rejected before a same-status conflict
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send "PATCH" to "/vocabularies/{A}" with JSON "{\"status\":\"ACTIVE\",\"extra\":true}" as "ga-admin"
    Then the response status is "400"
    And the problem has one issue with in "body" and name "extra"
    And vocabulary "A" has status "ACTIVE"

  @D51 @D52 @D48 @negative @BLG-err-problem @API-45
  Scenario: A malformed request to an unknown name gets 400 before 404
    Given I am authenticated as "ga-admin"
    When I send "PATCH" to "/vocabularies/{Missing}" with JSON "{\"unknown\":true}" as "ga-admin"
    Then the response status is "400"
    And the problem has an issue with in "body" and name "unknown"

  @D86 @MSV-09
  Scenario: A correlation id is returned unchanged
    Given I am authenticated as "ga-viewer"
    And the client sends header "X-Correlation-Id" with value "corr-{run}"
    When I send "GET" to "/vocabularies" as "ga-viewer"
    Then the response status is "200"
    And the response header "X-Correlation-Id" is "corr-{run}"

  @D86 @MSV-09
  Scenario: A missing correlation id is created
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/vocabularies" as "ga-viewer"
    Then the response status is "200"
    And the response header "X-Correlation-Id" is present
