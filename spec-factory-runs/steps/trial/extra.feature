Feature: Tests of the BP02B step files that the locked suite did not have

  @SIMPL-18177 @D29
  Scenario: The file of a deprecated version can still be downloaded
    Given I am authenticated as "ga-admin"
    And the request file is "fixtures/valid.ttl"
    And a vocabulary "Vocab{run}" exists from the request file with description "Version one"
    When I send "PATCH" to "/vocabularies/Vocab{run}/versions/1" with JSON:
      """
      {"status": "DEPRECATED"}
      """
    Then the response status is 200
    When I download version 1 of "Vocab{run}"
    Then the response status is 200
    And the downloaded content equals the request file

  @SIMPL-18183 @D9 @D12 @negative
  Scenario: Two missing own vocabularies are reported together
    Given I am authenticated as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix one: <{contentBase}/content/MissingOne{run}#> .
      @prefix two: <{contentBase}/content/MissingTwo{run}#> .
      ex:s ex:related one:Thing, two:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value              |
      | name        | Vocab{run}         |
      | description | Missing references |
      | changelog   | Initial version.   |
    Then the response status is 400
    And the response has 2 issues
    And the response issue details contain "Referenced internal vocabulary 'MissingOne{run}' does not exist."
    And the response issue details contain "Referenced internal vocabulary 'MissingTwo{run}' does not exist."
    And no vocabulary named Vocab{run} is listed

  @D12 @D42
  Scenario: After removing an external vocabulary the warning is back
    Given I am authenticated as "ga-admin"
    And an external vocabulary "External{run}" exists with namespace "https://example.org/shared/{run}/"
    When I send "DELETE" to "/external-vocabularies/External{run}"
    Then the response status is 204
    Given the request file content is:
      """
      @prefix ex: <http://example.org/{run}/> .
      @prefix outside: <https://example.org/shared/{run}/> .
      ex:s ex:related outside:Thing .
      """
    When I send "POST" to "/vocabularies" with form fields:
      | field       | value            |
      | name        | Vocab{run}       |
      | description | After removal    |
      | changelog   | Initial version. |
    Then the response status is 201
    And the response has validation warning with code "externalReferenceSkipped"
