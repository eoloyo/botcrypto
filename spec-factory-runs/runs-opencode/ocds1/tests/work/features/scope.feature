Feature: Decided scope and consumer visibility

  @D1 @D6 @D19 @E2 @E4
  Scenario: A CPSV-like Turtle upload needs no seed data and is visible in the list
    Given I am authenticated as "ga-admin"
    When I create vocabulary "Cpsv" with description "Core Public Service vocabulary" and changelog "Initial version." and this content
      """
      @prefix cpsv: <https://example.com/{run}/cpsv#> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      cpsv:PublicService a skos:Concept ;
        skos:prefLabel "Public service"@en .
      """
    Then the response status is "201"
    And the response field "version" is the integer "1"
    When I send "GET" to "/vocabularies?name={run}" as "ga-viewer"
    Then the response status is "200"
    And the list item names are "{Cpsv}"

  @D1 @D139 @D48 @negative @BLG-err-problem @API-45
  Scenario: Internal vocabularies have no delete operation
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I send "DELETE" to "/vocabularies/{A}" as "ga-admin"
    Then the response status is "405"
    And the response content type is "application/problem+json"
    And the response field "status" is the integer "405"
    And the response header "Allow" is present
    And vocabulary "A" has status "ACTIVE"

  @D38 @D45
  Scenario: Consumers read the current status through search after a status change
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    When I send "POST" to "/vocabularies/searches" with JSON "{\"items\":[{\"name\":\"{A}\"}]}" as "ga-viewer"
    Then the response status is "200"
    And the search results are "A:2:true:ACTIVE"
    Given vocabulary "A" has status "DEPRECATED"
    When I send "POST" to "/vocabularies/searches" with JSON "{\"items\":[{\"name\":\"{A}\"}]}" as "ga-viewer"
    Then the response status is "200"
    And the search results are "A:2:true:DEPRECATED"
