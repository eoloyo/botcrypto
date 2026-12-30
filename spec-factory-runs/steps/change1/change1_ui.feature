@ui
Feature: Change 1 - the four choices, on the screens

  @AC_SIMPL-18172_AC2 @D213
  Scenario: The new version form warns that a deprecated vocabulary becomes active again
    Given a deprecated vocabulary "Again{run}" exists
    And I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies/Again{run}/versions/new"
    Then the UI status contains "This vocabulary is deprecated. Submitting makes it active again."
    When I fill the UI field "Description" with "Second description"
    And I fill the UI field "Change log" with "Second change"
    And I upload a valid UI Turtle file
    And I click the UI button "Submit"
    Then the UI path is "/vocabularies/Again{run}/versions/2"
    And the UI status contains "Version 2 of Again{run} was created."
    And UI version 2 of "Again{run}" shows "Active"
    And UI version 1 of "Again{run}" shows "Deprecated"
    And the UI vocabulary "Again{run}" has status "ACTIVE"

  @D213
  Scenario: The new version form of an active vocabulary has no such warning
    Given a vocabulary "Normal{run}" exists
    And I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies/Normal{run}/versions/new"
    Then the UI shows text "Submitting creates version 2 and deprecates every older ACTIVE version."
    And the UI does not show text "Submitting makes it active again."

  @AC_SIMPL-18174_AC1 @D214
  Scenario: The version list follows a status change of the vocabulary
    Given a vocabulary "Follow{run}" has 2 versions
    And I am signed in to the UI as "ga-admin"
    When I filter the UI list by name "{run}"
    And I choose the UI row action "Deprecate" for "Follow{run}"
    And I click the UI button "Confirm"
    Then the UI status contains "Status of Follow{run} changed to Deprecated."
    When I open the UI path "/vocabularies/Follow{run}"
    Then UI version 2 of "Follow{run}" shows "Deprecated"
    And UI version 1 of "Follow{run}" shows "Deprecated"
    When I open the UI path "/vocabularies"
    And I filter the UI list by name "{run}"
    And I choose the UI row action "Activate" for "Follow{run}"
    And I click the UI button "Confirm"
    Then the UI status contains "Status of Follow{run} changed to Active."
    When I open the UI path "/vocabularies/Follow{run}"
    Then UI version 2 of "Follow{run}" shows "Active"
    And UI version 1 of "Follow{run}" shows "Deprecated"

  @AC_SIMPL-18184_AC2 @AC_SIMPL-18184_AC4 @D212 @negative
  Scenario: A new version with a deprecated reference is refused on the screen
    Given a vocabulary "Legacy{run}" has 2 versions
    And a vocabulary "Consumer{run}" exists
    And I am signed in to the UI as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/legacy-update/> .
      @prefix legacy: <{contentBase}/content/Legacy{run}/versions/1> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "Legacy update"@en .
      """
    When I open the UI path "/vocabularies/Consumer{run}/versions/new"
    And I fill the UI field "Description" with "Deprecated reference"
    And I fill the UI field "Change log" with "Uses an old version"
    And I upload the UI request file
    And I click the UI button "Submit"
    Then the UI region "Validation report" is visible
    And the UI alert contains "1 error found"
    And the UI region "Validation report" contains "Referenced internal vocabulary 'Legacy{run}' version 1 is deprecated. Use version 2, the latest ACTIVE version."
    And the UI path is "/vocabularies/Consumer{run}/versions/new"
    And the UI vocabulary "Consumer{run}" still has 1 version
