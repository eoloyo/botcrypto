@ui @MACH-04
Feature: Vocabulary list, details and downloads in the UI

  @AC_SIMPL-18161_AC1 @AC_SIMPL-18195_AC1 @D16 @D18 @D23 @D31 @D60 @D72 @D75 @D100 @D159 @DDD-04 @DDD-05
  Scenario: The list shows decided metadata and administrator actions
    Given a UI vocabulary "Vocab{run}" has version 1 with description "First description", change log "Initial change" and content:
      """
      @prefix ex: <http://example.org/{run}/one/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "One"@en .
      """
    And UI version 2 of "Vocab{run}" has description "Second description", change log "Second change" and content:
      """
      @prefix ex: <http://example.org/{run}/two/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "Two"@en .
      """
    And I am signed in to the UI as "ga-admin"
    When I filter the UI list by name "{run}"
    Then the UI list columns are "Name,Status,Latest version,Description,Creator,Date created,Last updated,Actions"
    And the UI row for "Vocab{run}" shows "Vocab{run},Active,2,Second description,ga-admin@example.com"
    And the UI row dates for "Vocab{run}" use UTC format
    When I open the UI row actions for "Vocab{run}"
    Then the UI row actions are "View vocabulary details,History,Download vocabulary,Update,Deprecate"

  @AC_SIMPL-18161_AC2 @D24 @D34 @D72 @D75 @D114 @negative
  Scenario: A list failure shows one alert with the problem detail
    Given I am signed in to the UI as "ga-admin"
    And the UI API "GET" "/vocabularies" answers 500 with detail "List store failure"
    When I open the UI path "/vocabularies"
    Then the UI alert contains all of "The vocabulary list could not be loaded.|List store failure"
    And there is 1 UI alert

  @AC_SIMPL-18163_AC1 @D19 @D20 @D23 @D34 @D72 @D177
  Scenario: Name, status and creation date filters update the list
    Given vocabularies "Alpha{run},Beta{run},Gamma{run}" exist
    And vocabulary "Beta{run}" is changed to vocabulary status "DEPRECATED"
    And I am signed in to the UI as "ga-viewer"
    When I filter the UI list by name "{run}"
    And I select the UI vocabulary status "Active" and apply the filters
    Then the UI table names are "Alpha{run},Gamma{run}"
    When I select the UI vocabulary status "Deprecated" and apply the filters
    Then the UI table names are "Beta{run}"
    When I select the UI vocabulary status "All statuses" and apply the filters
    And I filter the UI list by the creation date of "Alpha{run}"
    Then the UI table names are "Alpha{run},Beta{run},Gamma{run}"
    When I filter the UI list by name "NoMatch{run}"
    Then the UI shows text "No vocabularies found."
    And there is no UI page counter

  @AC_SIMPL-18163_AC2 @D23 @D50 @D128 @D163
  Scenario: Sortable columns reverse the active sort and mark its direction
    Given vocabularies "Alpha{run},Beta{run},Gamma{run}" exist
    And vocabulary "Beta{run}" is changed to vocabulary status "DEPRECATED"
    And I am signed in to the UI as "ga-viewer"
    When I filter the UI list by name "{run}"
    Then the UI table names are "Alpha{run},Beta{run},Gamma{run}"
    When I click the UI column "Name"
    Then the UI column "Name" has sort "descending"
    And the UI table names are "Gamma{run},Beta{run},Alpha{run}"
    When I click the UI column "Name"
    Then the UI column "Name" has sort "ascending"
    And the UI table names are "Alpha{run},Beta{run},Gamma{run}"
    When I click the UI column "Status"
    Then the UI column "Status" has sort "ascending"
    And the UI table names are "Alpha{run},Gamma{run},Beta{run}"
    When I click the UI column "Status"
    Then the UI column "Status" has sort "descending"
    And the UI table names are "Beta{run},Alpha{run},Gamma{run}"
    When I click the UI column "Date created"
    Then the UI column "Date created" has sort "ascending"
    When I click the UI column "Date created"
    Then the UI column "Date created" has sort "descending"
    When I click the UI column "Last updated"
    Then the UI column "Last updated" has sort "ascending"
    When I click the UI column "Last updated"
    Then the UI column "Last updated" has sort "descending"

  @D22 @D34 @D115
  Scenario: The list uses server pages of twenty rows
    Given 21 UI vocabularies exist with prefix "Page{run}"
    And I am signed in to the UI as "ga-viewer"
    When I filter the UI list by name "{run}"
    Then there are 20 UI table rows
    And the UI shows text "Page 1 of 2"
    And the UI button "Previous page" is disabled
    And the UI button "Next page" is enabled
    When I click the UI button "Next page"
    Then the UI shows text "Page 2 of 2"
    And there are 1 UI table rows
    And the UI button "Previous page" is enabled
    And the UI button "Next page" is disabled
    And I wait for a stable UI page
    When I click the UI button "Previous page"
    Then the UI shows text "Page 1 of 2"
    And there are 20 UI table rows

  @AC_SIMPL-18167_AC1 @AC_SIMPL-18176_AC1 @AC_SIMPL-18176_AC2 @D16 @D35 @D60 @D72 @D75 @DDD-04 @DDD-05
  Scenario: A viewer opens newest-first history with deprecated versions
    Given a UI vocabulary "History{run}" has version 1 with description "First description", change log "Initial change" and content:
      """
      @prefix ex: <http://example.org/{run}/history-one/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "One"@en .
      """
    And UI version 2 of "History{run}" has description "Second description", change log "Second change" and content:
      """
      @prefix ex: <http://example.org/{run}/history-two/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "Two"@en .
      """
    And I am signed in to the UI as "ga-viewer"
    When I filter the UI list by name "{run}"
    And I choose the UI row action "History" for "History{run}"
    Then the UI path is "/vocabularies/History{run}"
    And the UI heading is "History{run}"
    And the UI version columns are "Version,Status,Date created,Description,Change log,Actions"
    And the UI version order is "2,1"
    And UI version 2 of "History{run}" shows "Active,Second description,Second change"
    And UI version 1 of "History{run}" shows "Deprecated,First description,Initial change"
    And the UI link "Back to vocabulary list" is visible

  @AC_SIMPL-18176_AC3 @AC_SIMPL-18452_AC1 @D35 @D75 @D163
  Scenario: Selecting a version opens its full metadata panel
    Given a UI vocabulary "Metadata{run}" has version 1 with description "First description", change log "Initial change" and content:
      """
      @prefix ex: <http://example.org/{run}/metadata-one/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "One"@en .
      """
    And UI version 2 of "Metadata{run}" has description "Second description", change log "Second change" and content:
      """
      @prefix ex: <http://example.org/{run}/metadata-two/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "Two"@en .
      """
    And I am signed in to the UI as "ga-viewer"
    When I open the UI path "/vocabularies/Metadata{run}/versions/1"
    Then the UI region "Version 1" is visible
    And the UI selected row for version 1 has aria-current "true"
    And the UI region "Version 1" shows "Deprecated,First description,Initial change,ga-admin@example.com"
    And the UI region "Version 1" has a UTC creation date

  @AC_SIMPL-18165_AC1 @D29 @D35
  Scenario: The list download contains the latest version content
    Given a UI vocabulary "Latest{run}" has version 1 with description "First description", change log "Initial change" and content:
      """
      @prefix ex: <http://example.org/{run}/latest-one/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "One"@en .
      """
    And UI version 2 of "Latest{run}" has description "Second description", change log "Second change" and content:
      """
      @prefix ex: <http://example.org/{run}/latest-two/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "Two"@en .
      """
    And I am signed in to the UI as "ga-viewer"
    When I filter the UI list by name "{run}"
    And I download the UI row action "Download vocabulary" for "Latest{run}"
    Then the UI download is named "Latest{run}.ttl"
    And the UI download contains the stored content of version 2 of "Latest{run}"
    When I choose the UI row action "View vocabulary details" for "Latest{run}"
    Then the UI heading is "Latest{run}"
    And the UI shows text "Second description"

  @AC_SIMPL-18452_AC2 @D29
  Scenario: A selected version downloads its own exact content
    Given a UI vocabulary "Selected{run}" has version 1 with description "First description", change log "Initial change" and content:
      """
      @prefix ex: <http://example.org/{run}/selected-one/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "One"@en .
      """
    And UI version 2 of "Selected{run}" has description "Second description", change log "Second change" and content:
      """
      @prefix ex: <http://example.org/{run}/selected-two/> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:Scheme a skos:ConceptScheme ; skos:prefLabel "Two"@en .
      """
    And I am signed in to the UI as "ga-viewer"
    When I open the UI path "/vocabularies/Selected{run}/versions/1"
    And I download UI version 1
    Then the UI download is named "Selected{run}-v1.ttl"
    And the UI download contains the stored content of version 1 of "Selected{run}"

  @AC_SIMPL-18178_AC1 @D3 @D36 @D72 @D115 @DDD-04 @DDD-05
  Scenario: Deprecated vocabularies have list and details warnings
    Given a deprecated vocabulary "Deprecated{run}" exists
    And I am signed in to the UI as "ga-viewer"
    When I filter the UI list by name "{run}"
    Then the UI row for "Deprecated{run}" has warning "This vocabulary is deprecated. Its use is discouraged."
    When I choose the UI row action "View vocabulary details" for "Deprecated{run}"
    Then the UI status contains "This vocabulary is deprecated. Its use is discouraged."

  @AC_SIMPL-18559_AC1 @D36 @D64 @D118
  Scenario: A deprecated version links to the latest ACTIVE version
    Given a vocabulary "Linked{run}" has 2 versions
    And I am signed in to the UI as "ga-viewer"
    When I open the UI path "/vocabularies/Linked{run}/versions/1"
    Then the UI region "Version 1" contains "This version is deprecated."
    And the UI region "Version 1" has link "Latest ACTIVE version: 2"
    When I follow the UI region link "Latest ACTIVE version: 2" within "Version 1"
    Then the UI path is "/vocabularies/Linked{run}/versions/2"
    And the UI region "Version 2" is visible
    And the UI region "Version 2" does not contain "Latest ACTIVE version:"

  @AC_SIMPL-18559_AC2 @D36 @D64
  Scenario: A deprecated version without an ACTIVE version has no recommendation
    Given a vocabulary "NoActive{run}" exists
    And version 1 of vocabulary "NoActive{run}" has version status "DEPRECATED"
    And I am signed in to the UI as "ga-viewer"
    When I open the UI path "/vocabularies/NoActive{run}/versions/1"
    Then the UI region "Version 1" contains "This version is deprecated."
    And the UI region "Version 1" does not contain "Latest ACTIVE version:"

  @a11y @Q6 @D123 @NFR-10
  Scenario: The vocabulary list has no WCAG 2.1 AA axe violations
    Given I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies"
    And I run the axe accessibility check

  @a11y @Q6 @D35 @D123 @NFR-10
  Scenario: The vocabulary details page has no WCAG 2.1 AA axe violations
    Given a vocabulary "A11yDetails{run}" exists
    And I am signed in to the UI as "ga-admin"
    When I open the UI path "/vocabularies/A11yDetails{run}"
    And I run the axe accessibility check
