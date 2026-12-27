Feature: Vocabulary content download

  @D29 @D70 @D26 @AC_SIMPL-18196_AC1
  Scenario: Downloading the latest content returns the stored bytes as Turtle
    When I create vocabulary "ContentLatest" with description "Content download" and changelog "Initial version." and this Turtle file
      """
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      @prefix own: <https://example.org/content#> .
      own:Scheme a skos:ConceptScheme ;
          skos:prefLabel "Content download"@en .
      """
    Then the response status is 201
    When I request the content of vocabulary "ContentLatest"
    Then the response is the latest content of vocabulary "ContentLatest"

  @D29 @D70
  Scenario: Downloading a version returns that version and the latest download follows the newest version
    Given a vocabulary named "ContentVersion" exists with 2 versions
    When I request version "1" content of vocabulary "ContentVersion"
    Then the response is the content of vocabulary "ContentVersion" version 1
    When I request version "2" content of vocabulary "ContentVersion"
    Then the response is the content of vocabulary "ContentVersion" version 2
    When I request the content of vocabulary "ContentVersion"
    Then the response is the latest content of vocabulary "ContentVersion"

  @D29 @D55 @D66 @D49 @BLG-err-problem @negative
  Scenario: Downloading unknown or invalid content paths is rejected
    Given a vocabulary named "ContentPaths" exists
    Given I am authenticated as the administrator
    When I send a GET request to "/content/UnknownVocabularyName"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    And the problem detail is "Vocabulary with name 'UnknownVocabularyName' was not found."
    And the response has exactly one issue in "path" named "vocabularyName"
    When I request version "9" content of vocabulary "ContentPaths"
    Then the response is a problem with status 404 and type "urn:problem-type:belgif:resourceNotFound"
    And the problem detail is "Version 9 of vocabulary '{name:ContentPaths}' was not found."
    And the response has exactly one issue in "path" named "version"
    When I send a GET request to "/content/Bad-Name!"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "path" named "vocabularyName"
    When I request version "0" content of vocabulary "ContentPaths"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has exactly one issue in "path" named "version"

  @D63 @D127 @D151 @D29 @negative
  Scenario: Content negotiation follows the decided media types
    Given a vocabulary named "ContentAccept" exists
    When I send a GET request to "/content/@mapped:ContentAccept" with Accept "application/json"
    Then the response is a problem with status 406 and type "urn:problem-type:simpl:notAcceptable"
    And the problem title is "Not Acceptable"
    And the response has no issues
    When I send a GET request to "/content/@mapped:ContentAccept" with Accept "text/turtle"
    Then the response status is 200
    And the response content type is "text/turtle"
    When I send a GET request to "/content/@mapped:ContentAccept" with Accept "*/*"
    Then the response status is 200
    When I send a GET request to "/content/@mapped:ContentAccept" with Accept "application/*"
    Then the response status is 200
    And the response content type is "text/turtle"
    When I send a GET request to "/vocabularies/@mapped:ContentAccept" with Accept "text/turtle"
    Then the response is a problem with status 406 and type "urn:problem-type:simpl:notAcceptable"
    When I send a GET request to "/vocabularies/@mapped:ContentAccept" with Accept "application/problem+json"
    Then the response status is 200
    And the response content type is "application/json"
    When I send a GET request to "/vocabularies/@mapped:ContentAccept" with Accept "application/*"
    Then the response status is 200
    And the response content type is "application/json"
