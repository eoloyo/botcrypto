Feature: Health and operational endpoints

  @D44 @D134 @NFR-07 @BLG-hlth-res
  Scenario: Health is available without a token
    Given I am not authenticated
    When I send a GET request to "/health"
    Then the response status is 200
    And the response content type is "application/json"
    And the health status is "UP"

  @D149 @D21 @OWT-A05 @BLG-err-problem @negative
  Scenario: Health rejects an unknown query parameter
    Given I am not authenticated
    When I send a GET request to "/health?unexpected=1"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "query" named "unexpected"

  @D86 @NFR-08
  Scenario: Correlation id is echoed and tracing headers are accepted
    Given I am not authenticated
    When I send a GET request to "/health" with header "X-Correlation-Id: corr-fixed-123"
    Then the response status is 200
    And the response header "X-Correlation-Id" is "corr-fixed-123"
    When I send a GET request to "/health" with tracing headers
    Then the response status is 200
    And the response header "X-Correlation-Id" is present
    When I send a GET request to "/health"
    Then the response status is 200
    And the response header "X-Correlation-Id" is present
