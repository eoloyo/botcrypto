@ui @MACH-04
Feature: Vocabulary creation, update and validation in the UI

  @AC_SIMPL-18169_AC1 @D32 @D37 @D60 @D74 @D75 @D141
  Scenario: The creation form has required fields and no version or change log
    Given I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies"
    And I click the UI button "New Vocabulary +"
    Then the UI path is "/vocabularies/new"
    And the UI required fields are "Name,Description,Vocabulary file"
    And the UI has no field "Change log"
    And the UI has no field "Version"
    And the UI button "Submit" is visible
    And the UI button "Cancel" is visible

  @AC_SIMPL-18169_AC2 @D37 @D62 @D101 @negative
  Scenario: Submit checks every empty field and focuses the first error
    Given I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies/new"
    And I click the UI button "Submit"
    Then the UI fields "Name,Description,Vocabulary file" have errors
    And the UI field "Name" has focus
    And no UI API "POST" request was sent

  @AC_SIMPL-18169_AC2 @D37 @D62 @D101 @negative
  Scenario: A malformed name keeps Submit enabled but sends nothing
    Given I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies/new"
    And I fill the UI field "Name" with "invalid"
    And I fill the UI field "Description" with "Invalid name"
    And I upload a valid UI Turtle file
    And I click the UI button "Submit"
    Then the UI field "Name" has an error
    And the UI field "Name" has focus
    And the UI button "Submit" is enabled
    And no UI API "POST" request was sent

  @AC_SIMPL-18169_AC2 @D15 @D37 @D161 @negative
  Scenario: A duplicate name shows the conflict above the open form
    Given a vocabulary "Duplicate{run}" exists
    And I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies/new"
    And I fill the UI field "Name" with "Duplicate{run}"
    And I fill the UI field "Description" with "Duplicate description"
    And I upload a valid UI Turtle file
    And I click the UI button "Submit"
    Then the UI alert contains "Vocabulary with name 'Duplicate{run}' already exists."
    And the UI path is "/vocabularies/new"
    And the UI field "Name" has value "Duplicate{run}"
    And the UI field "Description" has value "Duplicate description"
    And the UI vocabulary "Duplicate{run}" still has 1 version

  @AC_SIMPL-18169_AC2 @D13 @D62 @D76 @Q2 @negative
  Scenario: A file over 5 MB is refused in the browser
    Given I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies/new"
    And I upload a UI file of 5242881 bytes
    Then the UI shows text "The file is larger than 5 MB."
    And the UI button "Submit" is disabled
    And no UI API "POST" request was sent

  @AC_SIMPL-18180_AC1 @AC_SIMPL-18180_AC5 @D9 @D13 @D60 @D62 @D200 @negative
  Scenario: Browser syntax checking locates an error and blocks Submit
    Given I am signed in to the UI as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/broken/> .
      this is not Turtle
      """
    When I open the UI path "/vocabularies/new"
    And I upload the UI request file
    Then the UI syntax error mentions line "2"
    And the UI button "Submit" is disabled
    And no UI API "POST" request was sent

  @AC_SIMPL-18180_AC4 @D13 @D62
  Scenario: A valid upload shows the browser syntax success text
    Given I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies/new"
    And I upload a valid UI Turtle file
    Then the UI shows text "Syntax check passed."
    And the UI button "Submit" is enabled

  @AC_SIMPL-18180_AC2 @AC_SIMPL-18182_AC2 @AC_SIMPL-18186_AC1 @AC_SIMPL-18193_AC1 @D6 @D14 @D32 @D72
  Scenario: Valid creation publishes ACTIVE version 1 automatically
    Given I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies/new"
    And I fill the UI field "Name" with "Created{run}"
    And I fill the UI field "Description" with "Created through UI"
    And I upload a valid UI Turtle file
    And I click the UI button "Submit"
    Then the UI path is "/vocabularies/Created{run}"
    And the UI status contains "Version 1 of Created{run} was created."
    And the UI heading is "Created{run}"
    And the UI shows text "Active"
    And the UI vocabulary "Created{run}" has status "ACTIVE"
    And there is no UI region "Validation report"

  @AC_SIMPL-18180_AC2 @AC_SIMPL-18180_AC6 @AC_SIMPL-18180_AC7 @AC_SIMPL-18180_AC8 @AC_SIMPL-18182_AC1 @AC_SIMPL-18182_AC3 @AC_SIMPL-18193_AC2 @D9 @D14 @D65 @D90 @D109 @negative
  Scenario: Semantic submit reports every error and allows correction
    Given I am signed in to the UI as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/semantic/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:first skos:prefLabel "One"@en, "Uno"@en .
      ex:second skos:prefLabel "Two"@en, "Dos"@en .
      """
    When I open the UI path "/vocabularies/new"
    And I fill the UI field "Name" with "Semantic{run}"
    And I fill the UI field "Description" with "Semantic errors"
    And I upload the UI request file
    And I click the UI button "Submit"
    Then the UI region "Validation report" is visible
    And the UI alert contains "2 errors found"
    And the UI region "Validation report" contains "Duplicate preferred label for the same language"
    And the UI region "Validation report" contains "resource '<http://example.org/{run}/semantic/first>', language 'en'"
    And the UI region "Validation report" contains "resource '<http://example.org/{run}/semantic/second>', language 'en'"
    And the UI path is "/vocabularies/new"
    And no UI vocabulary "Semantic{run}" exists
    When I upload a valid UI Turtle file
    And I click the UI button "Submit"
    Then the UI path is "/vocabularies/Semantic{run}"
    And the UI status contains "Version 1 of Semantic{run} was created."

  @AC_SIMPL-18172_AC1 @D33 @D46 @D74 @D75 @D141
  Scenario: The update form is prefilled and has no manual version field
    Given a UI vocabulary "Prefill{run}" has version 1 with description "Existing description", change log "Initial change" and content:
      """
      @prefix ex: <http://example.org/{run}/prefill/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "Existing"@en .
      """
    And I am signed in to the UI as "ga-admin"
    When I filter the UI list by name "{run}"
    And I choose the UI row action "Update" for "Prefill{run}"
    Then the UI path is "/vocabularies/Prefill{run}/versions/new"
    And the UI field "Description" has value "Existing description"
    And the UI field "Change log" is empty
    And the UI required fields are "Description,Change log,Vocabulary file"
    And the UI shows text "Prefill{run}.ttl (current content)"
    And the UI shows text "Syntax check passed."
    And the UI shows text "Submitting creates version 2 and deprecates every older ACTIVE version."
    And the UI has no field "Name"
    And the UI has no field "Version"

  @AC_SIMPL-18172_AC2 @AC_SIMPL-18180_AC3 @AC_SIMPL-18182_AC2 @AC_SIMPL-18186_AC1 @AC_SIMPL-18189_AC1 @AC_SIMPL-18189_AC2 @AC_SIMPL-18189_AC3 @AC_SIMPL-18191_AC1 @AC_SIMPL-18193_AC1 @D4 @D14 @D33 @D46 @D113 @D180
  Scenario: A valid update assigns version 2 and deprecates version 1
    Given a vocabulary "Updated{run}" exists
    And I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies/Updated{run}/versions/new"
    And I fill the UI field "Description" with "Second description"
    And I fill the UI field "Change log" with "Second change"
    And I upload a valid UI Turtle file
    And I click the UI button "Submit"
    Then the UI path is "/vocabularies/Updated{run}/versions/2"
    And the UI status contains "Version 2 of Updated{run} was created."
    And the UI region "Version 2" is visible
    And UI version 2 of "Updated{run}" shows "Active,Second description,Second change"
    And UI version 1 of "Updated{run}" shows "Deprecated"
    And the UI vocabulary "Updated{run}" still has 2 versions

  @AC_SIMPL-18172_AC2 @D33 @D46
  Scenario: A description-only update submits the current content
    Given a UI vocabulary "DescriptionOnly{run}" has version 1 with description "First description", change log "Initial change" and content:
      """
      @prefix ex: <http://example.org/{run}/description-only/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "Original"@en .
      """
    And I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies/DescriptionOnly{run}/versions/new"
    And I fill the UI field "Description" with "Changed description"
    And I fill the UI field "Change log" with "Description only"
    And I click the UI button "Submit"
    Then the UI path is "/vocabularies/DescriptionOnly{run}/versions/2"
    And the UI status contains "Version 2 of DescriptionOnly{run} was created."
    And the UI stored content of version 2 of "DescriptionOnly{run}" matches version 1

  @AC_SIMPL-18180_AC3 @AC_SIMPL-18182_AC3 @D9 @D14 @D90 @negative
  Scenario: Update submit reports semantic errors and stores no version
    Given a vocabulary "InvalidUpdate{run}" exists
    And I am signed in to the UI as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/invalid-update/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:first skos:prefLabel "One"@en, "Uno"@en .
      """
    When I open the UI path "/vocabularies/InvalidUpdate{run}/versions/new"
    And I fill the UI field "Change log" with "Invalid update"
    And I upload the UI request file
    And I click the UI button "Submit"
    Then the UI region "Validation report" is visible
    And the UI alert contains "1 error found"
    And the UI region "Validation report" contains "Duplicate preferred label for the same language"
    And the UI vocabulary "InvalidUpdate{run}" still has 1 version

  @AC_SIMPL-18172_AC3 @D24 @D44 @D60 @D72 @D114 @negative
  Scenario: An unexpected update failure keeps the form and stores nothing
    Given a vocabulary "FailedUpdate{run}" exists
    And I am signed in to the UI as "ga-admin"
    And the UI API "POST" "/vocabularies/FailedUpdate{run}/versions" answers 500 with detail "Update store failure"
    When I open the UI path "/vocabularies/FailedUpdate{run}/versions/new"
    And I fill the UI field "Change log" with "Failed update"
    And I click the UI button "Submit"
    Then the UI alert contains all of "Something went wrong. Retry later or contact support.|Update store failure"
    And there is 1 UI alert
    And the UI path is "/vocabularies/FailedUpdate{run}/versions/new"
    And the UI field "Change log" has value "Failed update"
    And the UI vocabulary "FailedUpdate{run}" still has 1 version

  @D46 @D161 @negative
  Scenario: An identical update shows the conflict and keeps entered values
    Given a UI vocabulary "Identical{run}" has version 1 with description "Same description", change log "Initial change" and content:
      """
      @prefix ex: <http://example.org/{run}/identical/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "Same"@en .
      """
    And I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies/Identical{run}/versions/new"
    And I fill the UI field "Change log" with "No effective change"
    And I click the UI button "Submit"
    Then the UI alert contains "Version 1 of vocabulary 'Identical{run}' already has this content and description."
    And the UI path is "/vocabularies/Identical{run}/versions/new"
    And the UI field "Description" has value "Same description"
    And the UI field "Change log" has value "No effective change"
    And the UI vocabulary "Identical{run}" still has 1 version

  @AC_SIMPL-18184_AC1 @D11 @D47
  Scenario: An ACTIVE internal reference creates without a warning
    Given a vocabulary "ActiveRef{run}" exists
    And I am signed in to the UI as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/active-ref/> .
      @prefix active: <{contentBase}/content/ActiveRef{run}/versions/1> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "Active reference"@en .
      """
    When I open the UI path "/vocabularies/new"
    And I fill the UI field "Name" with "ActiveReference{run}"
    And I fill the UI field "Description" with "Active reference"
    And I upload the UI request file
    And I click the UI button "Submit"
    Then the UI path is "/vocabularies/ActiveReference{run}"
    And the UI status contains "Version 1 of ActiveReference{run} was created."
    And there is no UI region "Validation warnings"

  @AC_SIMPL-18184_AC2 @AC_SIMPL-18184_AC4 @D11 @D14 @D47 @D90 @D109
  Scenario: A deprecated reference warns and recommends the latest ACTIVE version
    Given a vocabulary "Legacy{run}" has 2 versions
    And I am signed in to the UI as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/legacy-ref/> .
      @prefix legacy: <{contentBase}/content/Legacy{run}/versions/1> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "Legacy reference"@en .
      """
    When I open the UI path "/vocabularies/new"
    And I fill the UI field "Name" with "LegacyReference{run}"
    And I fill the UI field "Description" with "Deprecated reference"
    And I upload the UI request file
    And I click the UI button "Submit"
    Then the UI path is "/vocabularies/LegacyReference{run}"
    And the UI status contains "Version 1 of LegacyReference{run} was created."
    And the UI region "Validation warnings" is visible
    And the UI status contains "1 warning found"
    And the UI region "Validation warnings" contains "Referenced internal vocabulary 'Legacy{run}' version 1 is deprecated. Use version 2, the latest ACTIVE version."
    And the UI region "Validation warnings" contains "prefix 'legacy' -> '{contentBase}/content/Legacy{run}/versions/1'"
    And the UI vocabulary "LegacyReference{run}" still has 1 version

  @AC_SIMPL-18184_AC2 @AC_SIMPL-18184_AC4 @D11 @D47
  Scenario: A reference to a deprecated vocabulary warns without a version recommendation
    Given a deprecated vocabulary "OldVocab{run}" exists
    And I am signed in to the UI as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/old-ref/> .
      @prefix old: <{contentBase}/content/OldVocab{run}/versions/1> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "Old reference"@en .
      """
    When I open the UI path "/vocabularies/new"
    And I fill the UI field "Name" with "OldReference{run}"
    And I fill the UI field "Description" with "Old vocabulary reference"
    And I upload the UI request file
    And I click the UI button "Submit"
    Then the UI path is "/vocabularies/OldReference{run}"
    And the UI region "Validation warnings" contains "Referenced internal vocabulary 'OldVocab{run}' version 1 is deprecated. The vocabulary 'OldVocab{run}' is deprecated."
    And the UI region "Validation warnings" does not contain "Use version"

  @AC_SIMPL-18184_AC3 @D9 @D12 @D47 @D90 @negative
  Scenario: A missing internal reference blocks creation with its location
    Given I am signed in to the UI as "ga-admin"
    And the request file content is:
      """
      @prefix ex: <http://example.org/{run}/missing-ref/> .
      @prefix missing: <{contentBase}/content/Missing{run}/versions/7> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "Missing reference"@en .
      """
    When I open the UI path "/vocabularies/new"
    And I fill the UI field "Name" with "MissingReference{run}"
    And I fill the UI field "Description" with "Missing reference"
    And I upload the UI request file
    And I click the UI button "Submit"
    Then the UI region "Validation report" is visible
    And the UI alert contains "1 error found"
    And the UI region "Validation report" contains "Referenced internal vocabulary 'Missing{run}' version 7 does not exist."
    And the UI region "Validation report" contains "prefix 'missing' -> '{contentBase}/content/Missing{run}/versions/7'"
    And no UI vocabulary "MissingReference{run}" exists

  @a11y @Q6 @D123 @D141 @NFR-10
  Scenario: The creation form has no WCAG 2.1 AA axe violations
    Given I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies/new"
    And I run the axe accessibility check

  @a11y @Q6 @D33 @D123 @D141 @NFR-10
  Scenario: The update form has no WCAG 2.1 AA axe violations
    Given a vocabulary "A11yUpdate{run}" exists
    And I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies/A11yUpdate{run}/versions/new"
    And the UI shows text "Syntax check passed."
    And I run the axe accessibility check
