Feature: Validation feedback, publication and access control in the UI

  @ui @AC_SIMPL-18180_AC1 @D13 @D60 @D200
  Scenario: File upload runs the decided browser syntax check
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/upload#> .
      ex:s ex:p ex:o .
      """
    Then the UI shows "Syntax check passed."
    And the Submit button is enabled

  @ui @AC_SIMPL-18180_AC2 @D9 @D13 @D14
  Scenario: Creation submit runs server semantic validation after browser syntax passes
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user enters "Ui{run}" in "Name"
    And the user enters "Semantic check" in "Description"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/create#> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "literal" .
      """
    Then the UI shows "Syntax check passed."
    When the user submits the form
    Then the UI displays a validation report
    And the UI shows "Literal value for object property"

  @ui @AC_SIMPL-18180_AC3 @D9 @D13 @D14
  Scenario: New version submit runs server semantic validation
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And the user is editing the new version form for vocabulary "A"
    When the user enters "Version two" in "Description"
    And the user enters "Second version." in "Change log"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/version#> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "literal" .
      """
    And the user submits the form
    Then the UI displays a validation report
    And the UI shows "Literal value for object property"
    And vocabulary "A" has only versions "1"

  @ui @AC_SIMPL-18180_AC4 @D13 @D14 @D200
  Scenario: Valid browser and server validation allow the flow to continue
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user enters "Ui{run}" in "Name"
    And the user enters "Valid vocabulary" in "Description"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/valid#> .
      ex:s ex:p ex:o .
      """
    Then the UI shows "Syntax check passed."
    And the Submit button is enabled
    When the user submits the form
    Then the user is redirected to "/vocabularies/Ui{run}"
    And the UI shows "Version 1 of Ui{run} was created."

  @ui @AC_SIMPL-18180_AC5 @D9 @D13 @D60 @D62
  Scenario: Browser syntax errors show their line and disable Submit
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/broken#> .
      ex:s ex:p ex:o .
      broken [[[
      """
    Then the UI shows "line 3"
    And the Submit button is disabled
    And no API request was sent

  @ui @AC_SIMPL-18180_AC6 @D9 @D14 @D75 @D90
  Scenario: Structure errors are listed with locations in the validation report
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user enters "Ui{run}" in "Name"
    And the user enters "Invalid structure" in "Description"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/structure#> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "literal" .
      """
    And the user submits the form
    Then the UI displays a validation report
    And the UI shows "Literal value for object property"
    And the UI shows "statement"
    And the UI shows "1 error found"

  @ui @AC_SIMPL-18180_AC7 @D9 @D14 @D90 @D109
  Scenario: Multiple semantic errors appear together in one report
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user enters "Ui{run}" in "Name"
    And the user enters "Invalid structure" in "Description"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/multiple#> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "literal" .
      ex:both a owl:ObjectProperty, owl:DatatypeProperty .
      ex:labels skos:prefLabel "First", "Second" .
      """
    And the user submits the form
    Then the UI displays a validation report
    And the UI shows "3 errors found"
    And the UI shows "Literal value for object property"
    And the UI shows "Property declared as both object and datatype property"
    And the UI shows "Duplicate preferred label for the same language"

  @ui @AC_SIMPL-18180_AC8 @D13 @D14 @D62
  Scenario: Blocking validation errors prevent completion until they are resolved
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user enters "Ui{run}" in "Name"
    And the user enters "Invalid structure" in "Description"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/resolve#> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "literal" .
      """
    And the user submits the form
    Then the UI displays a validation report
    And the UI does not show "Version 1 of Ui{run} was created."
    When the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/resolve#> .
      ex:s ex:p ex:o .
      """
    And the user submits the form
    Then the user is redirected to "/vocabularies/Ui{run}"

  @ui @AC_SIMPL-18182_AC1 @D9 @D13
  Scenario: Semantic validation starts only after syntax validation passes
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user enters "Ui{run}" in "Name"
    And the user enters "Semantic order" in "Description"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/order#> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "literal" .
      """
    Then the UI shows "Syntax check passed."
    When the user submits the form
    Then the UI displays a validation report
    And the UI shows "Literal value for object property"

  @ui @AC_SIMPL-18182_AC2 @D6 @D9 @D14
  Scenario: Successful semantic validation publishes the vocabulary
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user enters "Ui{run}" in "Name"
    And the user enters "Valid semantics" in "Description"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/semantic-valid#> .
      ex:s ex:p ex:o .
      """
    And the user submits the form
    Then the user is redirected to "/vocabularies/Ui{run}"
    And the UI shows "Active"

  @ui @AC_SIMPL-18182_AC3 @D9 @D14 @D75
  Scenario: Semantic failure produces a structured report
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user enters "Ui{run}" in "Name"
    And the user enters "Invalid semantics" in "Description"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/semantic-error#> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "literal" .
      """
    And the user submits the form
    Then the UI displays a validation report
    And the UI shows "Literal value for object property"
    And the UI shows "statement"

  @ui @AC_SIMPL-18184_AC4 @D11 @D14 @D47 @D72 @D90 @D109
  Scenario: Creation warnings identify the deprecated version and latest ACTIVE version
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And a vocabulary "Target" with description "Version one" and changelog "Initial version."
    And vocabulary "Target" has a new version with description "Version two" and changelog "Second version."
    And a vocabulary "Source" with description "Version one" and changelog "Initial version."
    And the user is editing the new version form for vocabulary "Source"
    When the user enters "Version two" in "Description"
    And the user enters "Reference change." in "Change log"
    And the user uploads this vocabulary content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ref: <{contentBase}/content/{Target}/versions/1> .
      ex:s ex:p ex:o .
      """
    And the user submits the form
    Then the user is redirected to "/vocabularies/{Source}/versions/2"
    And the element with role "region" has accessible name "Validation warnings"
    And the element with role "status" has accessible name "1 warning found"
    And the UI shows "Referenced internal vocabulary '{Target}' version 1 is deprecated. Use version 2, the latest ACTIVE version."
    And the UI shows "prefix 'ref' -> '{contentBase}/content/{Target}/versions/1'"

  @ui @AC_SIMPL-18186_AC1 @D6 @D14 @D72
  Scenario: A valid new vocabulary becomes ACTIVE without a manual publication action
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user enters "Ui{run}" in "Name"
    And the user enters "Automatic publication" in "Description"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/publish#> .
      ex:s ex:p ex:o .
      """
    And the user submits the form
    Then the user is redirected to "/vocabularies/Ui{run}"
    And the UI shows "Active"
    And the UI shows "Version 1 of Ui{run} was created."
    And the UI has no manual publication action

  @ui @AC_SIMPL-18193_AC1 @D14 @D72
  Scenario: Successful validation allows the UI flow to complete without errors
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user enters "Ui{run}" in "Name"
    And the user enters "Valid vocabulary" in "Description"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/report-valid#> .
      ex:s ex:p ex:o .
      """
    And the user submits the form
    Then the user is redirected to "/vocabularies/Ui{run}"
    And the UI shows "Version 1 of Ui{run} was created."
    And the UI does not show "Validation report"

  @ui @AC_SIMPL-18193_AC2 @D14 @D62 @D75 @D90
  Scenario: Validation errors show nature and location and block completion
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user enters "Ui{run}" in "Name"
    And the user enters "Invalid vocabulary" in "Description"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/report-error#> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "literal" .
      """
    And the user submits the form
    Then the element with role "region" has accessible name "Validation report"
    And the UI shows "Literal value for object property"
    And the UI shows "statement"
    And the UI does not show "Version 1 of Ui{run} was created."

  @ui @D75 @D90 @D109 @D114
  Scenario: Validation regions announce singular and plural counts once
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user enters "Ui{run}" in "Name"
    And the user enters "Invalid vocabulary" in "Description"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/counts#> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "literal" .
      """
    And the user submits the form
    Then the element with role "region" has accessible name "Validation report"
    And there is one alert containing "1 error found"
    When the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/counts#> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "literal" .
      ex:both a owl:ObjectProperty, owl:DatatypeProperty .
      ex:labels skos:prefLabel "First", "Second" .
      """
    And the user submits the form
    Then the element with role "region" has accessible name "Validation report"
    And there is one alert containing "3 errors found"

  @ui @D101 @D62
  Scenario: Field errors do not move the Submit button away from the pointer
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user submits the form
    Then the Submit button does not move when field errors appear
    And no API request was sent

  @ui @AC_SIMPL-18195_AC1 @D16 @D18
  Scenario: An administrator can access create, update and status actions
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    When the user opens "/vocabularies"
    Then the UI shows "New Vocabulary +"
    When the user chooses "Actions for {A}"
    Then the UI shows "Update"
    And the UI shows "Deprecate"
    When the user opens "/vocabularies/new"
    Then the form contains the field "Name"

  @ui @AC_SIMPL-18195_AC2 @D16 @D18 @D74
  Scenario: Restricted actions are hidden and direct form navigation shows authorization feedback
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    When the user opens "/vocabularies"
    Then the UI does not show "New Vocabulary +"
    When the user chooses "Actions for {A}"
    Then the UI does not show "Update"
    And the UI does not show "Deprecate"
    When the user attempts to open "/vocabularies/new"
    Then the UI shows "You are not authorized to perform this action."
    When the user attempts to open "/vocabularies/{A}/versions/new"
    Then the UI shows "You are not authorized to perform this action."

  @ui @AC_SIMPL-18195_AC3 @D18
  Scenario: An anonymous user is prompted to authenticate
    When the user attempts to open "/vocabularies"
    Then the user is prompted to authenticate

  @ui @AC_SIMPL-18559_AC1 @D3 @D36 @D64 @D118
  Scenario: A deprecated version warns and links the whole latest ACTIVE version text
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    When the user opens "/vocabularies/{A}/versions/1"
    Then the UI shows "This version is deprecated."
    And the UI shows a link "Latest ACTIVE version: 2" to "/vocabularies/{A}/versions/2"

  @ui @AC_SIMPL-18559_AC2 @D3 @D36 @D64
  Scenario: A deprecated version warns without a link when no ACTIVE version exists
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And version "1" of vocabulary "A" has status "DEPRECATED"
    When the user opens "/vocabularies/{A}/versions/1"
    Then the UI shows "This version is deprecated."
    And the UI does not show "Latest ACTIVE version:"

  @ui @D3 @D36 @D64
  Scenario: A version of a DEPRECATED vocabulary never recommends another version
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    And vocabulary "A" has status "DEPRECATED"
    When the user opens "/vocabularies/{A}/versions/1"
    Then the UI shows "This version is deprecated."
    And the UI does not show "Latest ACTIVE version:"
