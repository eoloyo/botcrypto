Feature: Secure every operation and preserve the HTTP contract

  @AC_SIMPL-18196_AC3 @AC_SIMPL-18196_AC4 @D16 @D17 @D51 @D84 @D162 @E1 @negative @BLG-err-problem @SEC-05
  Scenario Outline: Every secured operation rejects a missing token before other checks
    Given I am not authenticated
    When I send "<method>" to "<path>"
    Then the response status is 401
    And the response is a problem with type "urn:problem-type:simpl:unauthorized"
    And the response problem title is "Unauthorized"

    Examples:
      | method | path                                               |
      | GET    | /vocabularies                                      |
      | POST   | /vocabularies                                      |
      | POST   | /vocabularies/searches                             |
      | GET    | /vocabularies/Vocab{run}                           |
      | PATCH  | /vocabularies/Vocab{run}                           |
      | GET    | /vocabularies/Vocab{run}/versions                  |
      | POST   | /vocabularies/Vocab{run}/versions                  |
      | GET    | /vocabularies/Vocab{run}/versions/1                |
      | PATCH  | /vocabularies/Vocab{run}/versions/1                |
      | GET    | /content/Vocab{run}                                |
      | GET    | /content/Vocab{run}/versions/1                     |
      | GET    | /external-vocabularies                             |
      | POST   | /external-vocabularies                             |
      | POST   | /external-vocabulary/searches                      |
      | POST   | /external-vocabularies/content                     |
      | GET    | /external-vocabularies/External{run}/content       |
      | GET    | /external-vocabularies/External{run}               |
      | DELETE | /external-vocabularies/External{run}               |

  @AC_SIMPL-18196_AC2 @AC_SIMPL-18196_AC4 @D16 @D17 @D51 @D84 @D162 @negative @BLG-err-problem @SEC-05
  Scenario Outline: Every secured operation rejects a user with neither role
    Given I am authenticated as "ga-norole"
    When I send "<method>" to "<path>"
    Then the response status is 403
    And the response is a problem with type "urn:problem-type:simpl:forbidden"
    And the response problem title is "Forbidden"

    Examples:
      | method | path                                               |
      | GET    | /vocabularies                                      |
      | POST   | /vocabularies                                      |
      | POST   | /vocabularies/searches                             |
      | GET    | /vocabularies/Vocab{run}                           |
      | PATCH  | /vocabularies/Vocab{run}                           |
      | GET    | /vocabularies/Vocab{run}/versions                  |
      | POST   | /vocabularies/Vocab{run}/versions                  |
      | GET    | /vocabularies/Vocab{run}/versions/1                |
      | PATCH  | /vocabularies/Vocab{run}/versions/1                |
      | GET    | /content/Vocab{run}                                |
      | GET    | /content/Vocab{run}/versions/1                     |
      | GET    | /external-vocabularies                             |
      | POST   | /external-vocabularies                             |
      | POST   | /external-vocabulary/searches                      |
      | POST   | /external-vocabularies/content                     |
      | GET    | /external-vocabularies/External{run}/content       |
      | GET    | /external-vocabularies/External{run}               |
      | DELETE | /external-vocabularies/External{run}               |

  @AC_SIMPL-18196_AC2 @D16 @D17 @negative @BLG-err-problem
  Scenario Outline: A viewer is forbidden on every write operation
    Given I am authenticated as "ga-viewer"
    When I send "<method>" to "<path>"
    Then the response status is 403
    And the response is a problem with type "urn:problem-type:simpl:forbidden"
    And the response problem title is "Forbidden"

    Examples:
      | method | path                                         |
      | POST   | /vocabularies                                |
      | POST   | /vocabularies/Vocab{run}/versions            |
      | PATCH  | /vocabularies/Vocab{run}                     |
      | PATCH  | /vocabularies/Vocab{run}/versions/1          |
      | POST   | /external-vocabularies                       |
      | DELETE | /external-vocabularies/External{run}         |

  @AC_SIMPL-18196_AC1 @D16 @D40 @E1
  Scenario: A viewer can use every read and read-only POST operation
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Vocab{run}" exists
    And an external vocabulary "External{run}" exists with namespace "https://example.org/ns/{run}/"
    When I send "GET" to "/vocabularies?name={run}"
    Then the response status is 200
    When I send "GET" to "/vocabularies/Vocab{run}"
    Then the response status is 200
    When I send "GET" to "/vocabularies/Vocab{run}/versions"
    Then the response status is 200
    When I send "GET" to "/vocabularies/Vocab{run}/versions/1"
    Then the response status is 200
    When I send "GET" to "/content/Vocab{run}"
    Then the response status is 200
    When I send "GET" to "/content/Vocab{run}/versions/1"
    Then the response status is 200
    When I send "GET" to "/external-vocabularies"
    Then the response status is 200
    When I send "GET" to "/external-vocabularies/External{run}"
    Then the response status is 200
    When I send "GET" to "/external-vocabularies/External{run}/content"
    Then the response status is 200
    When I send "POST" to "/vocabularies/searches" with JSON:
      """
      {"items": [{"name": "Vocab{run}"}]}
      """
    Then the response status is 200
    When I send "POST" to "/external-vocabulary/searches" with JSON:
      """
      {"namespaceUri": "https://example.org/ns/{run}/"}
      """
    Then the response status is 200
    When I send "POST" to "/external-vocabularies/content" with JSON:
      """
      {"namespaceUri": "https://example.org/ns/{run}/"}
      """
    Then the response status is 200

  @AC_SIMPL-18196_AC1 @D16 @D40
  Scenario: An administrator can use every write operation
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Vocab{run}       |
      | description | Admin write      |
      | changelog   | Initial version. |
    Then the response status is 201
    When I send "POST" to "/vocabularies/Vocab{run}/versions" with form fields:
      | field       | value       |
      | description | Version two |
      | changelog   | Change.     |
    Then the response status is 201
    When I send "PATCH" to "/vocabularies/Vocab{run}" with JSON:
      """
      {"status": "DEPRECATED"}
      """
    Then the response status is 200
    When I send "PATCH" to "/vocabularies/Vocab{run}/versions/1" with JSON:
      """
      {"status": "ACTIVE"}
      """
    Then the response status is 200
    When I send "POST" to "/external-vocabularies" with form fields:
      | field       | value                          |
      | name        | External{run}                  |
      | namespaceUri | https://example.org/ns/{run}/ |
    Then the response status is 201
    When I send "DELETE" to "/external-vocabularies/External{run}"
    Then the response status is 204

  @D17 @D197 @D132 @E5 @negative @BLG-err-problem
  Scenario: A malformed bearer token gets 401
    Given I use an invalid token
    When I send "GET" to "/vocabularies"
    Then the response status is 401
    And the response is a problem with type "urn:problem-type:simpl:unauthorized"
    And the response problem title is "Unauthorized"

  @D17 @D197 @D132 @E5 @E7 @negative @BLG-err-problem
  Scenario: A token without the decided audience gets 401
    Given I use a token from client "noaud"
    When I send "GET" to "/vocabularies"
    Then the response status is 401
    And the response is a problem with type "urn:problem-type:simpl:unauthorized"
    And the response problem title is "Unauthorized"

  @D17 @D197 @D132 @E5 @E7 @negative @BLG-err-problem
  Scenario: A token from the wrong issuer gets 401
    Given I use a token from the other issuer
    When I send "GET" to "/vocabularies"
    Then the response status is 401
    And the response is a problem with type "urn:problem-type:simpl:unauthorized"
    And the response problem title is "Unauthorized"

  @D17 @D197 @D132 @E8 @negative @BLG-err-problem
  Scenario: An expired short-lived token gets 401
    Given I use a token from client "short"
    And I wait for the short token to expire
    When I send "GET" to "/vocabularies"
    Then the response status is 401
    And the response is a problem with type "urn:problem-type:simpl:unauthorized"
    And the response problem title is "Unauthorized"

  @D17 @D51 @D63 @negative @BLG-err-problem
  Scenario: Authentication and authorisation precede Accept and body validation
    Given I am not authenticated
    And header "Accept" is "application/xml"
    When I send "POST" to "/vocabularies" with raw body "bad" and content type text/plain
    Then the response status is 401
    Given I am authenticated as "ga-viewer"
    When I send "POST" to "/vocabularies" with raw body "bad" and content type text/plain
    Then the response status is 403
    Given I am authenticated as "ga-norole"
    When I send "GET" to "/vocabularies/Missing{run}?bad=value"
    Then the response status is 403

  @D63 @D127 @D151 @API-37
  Scenario Outline: A JSON operation honours every decided Accept value
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Vocab{run}" exists
    And header "Accept" is "<accept>"
    When I send "GET" to "/vocabularies/Vocab{run}"
    Then the response status is 200
    And the response content type is "application/json"

    Examples:
      | accept                 |
      | application/json       |
      | application/problem+json |
      | */*                    |
      | application/*          |

  @D63 @D151
  Scenario: No Accept header is accepted and success stays application/json
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Vocab{run}" exists
    And header "Accept" is absent
    When I send "GET" to "/vocabularies/Vocab{run}"
    Then the response status is 200
    And the response content type is "application/json"

  @D63 @D127
  Scenario: Content download negotiates Turtle including application wildcard
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Vocab{run}" exists
    And header "Accept" is "application/*"
    When I send "GET" to "/content/Vocab{run}"
    Then the response status is 200
    And the response content type is "text/turtle"
    Given header "Accept" is "application/json"
    When I send "GET" to "/content/Vocab{run}"
    Then the response status is 406
    And the response is a problem with type "urn:problem-type:simpl:notAcceptable"
    And the response has 0 issues

  @D15 @D51 @API-38 @negative @BLG-err-problem
  Scenario Outline: JSON operations reject a non-JSON request media type
    Given I am authenticated as "ga-admin"
    And a vocabulary "Vocab{run}" exists
    When I send "<method>" to "<path>" with raw body "plain" and content type text/plain
    Then the response status is 415
    And the response is a problem with type "urn:problem-type:simpl:unsupportedMediaType"

    Examples:
      | method | path                                  |
      | PATCH  | /vocabularies/Vocab{run}              |
      | PATCH  | /vocabularies/Vocab{run}/versions/1   |
      | POST   | /vocabularies/searches                |
      | POST   | /external-vocabulary/searches         |
      | POST   | /external-vocabularies/content        |

  @D67 @D122 @D126 @D133 @D139 @D166 @D172 @negative @BLG-err-problem
  Scenario Outline: Undeclared methods on declared paths get 405 before authentication
    Given I am not authenticated
    When I send "<method>" to "<path>"
    Then the response status is 405
    And the response is a problem
    And the response header "Allow" contains "<allowed>"

    Examples:
      | method  | path                      | allowed |
      | PUT     | /vocabularies             | GET     |
      | PUT     | /vocabularies             | POST    |
      | HEAD    | /vocabularies             | GET     |
      | OPTIONS | /vocabularies             | GET     |
      | TRACE   | /vocabularies             | GET     |
      | GET     | /vocabularies/searches    | POST    |
      | GET     | /external-vocabularies/content | POST |

  @D67 @D77 @D84 @D139 @negative @BLG-err-problem
  Scenario: A known undeclared method gets 405 with a token too
    Given I am authenticated as "ga-admin"
    When I send "PUT" to "/vocabularies"
    Then the response status is 405
    And the response is a problem
    And the response header "Allow" contains "GET"

  @D67 @D84 @D155 @negative @BLG-err-problem
  Scenario Outline: Unknown and internal paths are never served by an undeclared handler
    Given I am <auth>
    When I send "GET" to "<path>"
    Then the response status is <status>
    And the response is a problem

    Examples:
      | auth                       | path                   | status |
      | not authenticated          | /not-a-resource        | 401    |
      | authenticated as "ga-admin" | /not-a-resource        | 404    |
      | not authenticated          | /actuator               | 401    |
      | authenticated as "ga-admin" | /actuator               | 404    |
      | not authenticated          | /actuator/prometheus     | 401    |
      | authenticated as "ga-admin" | /actuator/prometheus     | 404    |
      | not authenticated          | /internal/metrics        | 401    |
      | authenticated as "ga-admin" | /internal/metrics        | 404    |

  @D67 @D172 @negative @BLG-err-problem
  Scenario: An unknown method gets 405 on an unknown path without Allow
    Given I am not authenticated
    When I send "QUERY" to "/not-a-resource"
    Then the response status is 405
    And the response is a problem
    And the response header "Allow" is absent

  @D67 @D172 @negative @BLG-err-problem
  Scenario Outline: HEAD and OPTIONS on unknown paths follow unknown-path authentication
    Given I am <auth>
    When I send "<method>" to "/not-a-resource"
    Then the response status is <status>
    And the response is a problem

    Examples:
      | method  | auth                       | status |
      | HEAD    | not authenticated          | 401    |
      | HEAD    | authenticated as "ga-admin" | 404    |
      | OPTIONS | not authenticated          | 401    |
      | OPTIONS | authenticated as "ga-admin" | 404    |

  @D67 @D158 @negative @BLG-err-problem
  Scenario Outline: Firewall rejections are problem responses before authentication
    Given I am not authenticated
    When I send "GET" to "<path>"
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has 0 issues

    Examples:
      | path                          |
      | /vocabularies/Bad%2FName      |
      | /vocabularies/%00             |

  @D122 @D158 @D178 @negative @BLG-err-problem
  Scenario: An excessively long URL gets 414 problem json
    Given I am not authenticated
    When I send "GET" to "/vocabularies?name={run}{longUrl}"
    Then the response status is 414
    And the response is a problem

  @D122 @D158 @D178 @negative @BLG-err-problem
  Scenario: Excessively large headers get 431 problem json
    Given I am not authenticated
    And header "X-Large-Test-Header" is "{longHeader}"
    When I send "GET" to "/vocabularies"
    Then the response status is 431
    And the response is a problem

  @D52 @negative @BLG-err-problem
  Scenario: A query parameter on DELETE is rejected
    Given I am authenticated as "ga-admin"
    And an external vocabulary "External{run}" exists with namespace "https://example.org/ns/{run}/"
    When I send "DELETE" to "/external-vocabularies/External{run}?unexpected=value"
    Then the response status is 400
    And the response has one issue in "query" named "unexpected"
    When I send "GET" to "/external-vocabularies/External{run}"
    Then the response status is 200

  @D86
  Scenario: A supplied correlation id is returned and trace context is accepted
    Given I am authenticated as "ga-viewer"
    And header "X-Correlation-Id" is "correlation-{run}"
    And header "traceparent" is "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01"
    When I send "GET" to "/vocabularies"
    Then the response status is 200
    And the response header "X-Correlation-Id" is "correlation-{run}"

  @D86
  Scenario: A missing correlation id is created
    Given I am authenticated as "ga-viewer"
    When I send "GET" to "/vocabularies"
    Then the response status is 200
    And the response header "X-Correlation-Id" is present

  @D164 @negative @BLG-err-problem
  Scenario: The local component does not rate-limit repeated token failures
    Given I am not authenticated
    When I send 12 requests with an invalid token to "/vocabularies"
    Then all repeated token requests have status 401

  @D44 @D108 @D134 @D149 @MACH-08 @NFR-07 @BLG-hlth-res
  Scenario: Health is public and rejects an unknown query parameter
    Given I am not authenticated
    When I send "GET" to "/health"
    Then the response status is 200
    And the response content type is "application/json"
    And the response JSON field "status" has a value matching "UP|DEGRADED"
    When I send "GET" to "/health?unexpected=value"
    Then the response status is 400
    And the response is a problem with type "urn:problem-type:belgif:badRequest"
    And the response has one issue in "query" named "unexpected"

  @D63 @D151 @API-36 @API-39
  Scenario: Negotiated responses carry Content-Type and Vary Accept
    Given I am authenticated as "ga-viewer"
    And a vocabulary "Vocab{run}" exists
    When I send "GET" to "/vocabularies/Vocab{run}"
    Then the response status is 200
    And the response content type is "application/json"
    And the response header "Vary" contains "Accept"
    When I send "GET" to "/content/Vocab{run}"
    Then the response status is 200
    And the response content type is "text/turtle"
    And the response header "Vary" contains "Accept"
