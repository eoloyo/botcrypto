Feature: Vocabulary list, details, forms and status changes in the UI

  @ui @AC_SIMPL-18161_AC1 @D25 @D27 @D28 @D31 @D34 @D60 @D72 @D100 @D159
  Scenario: The Vocabulary list shows the decided columns and row actions
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And the user is on the Vocabulary list
    When the user opens "/vocabularies"
    Then the UI shows the columns "Name|Status|Latest version|Description|Creator|Date created|Last updated|Actions"
    And the UI shows vocabulary "A" with status "ACTIVE"
    And the UI shows "ga-admin@example.com"
    And the UI shows dates in UTC format
    And the user chooses "Actions for {A}"
    And the UI shows "View vocabulary details"
    And the UI shows "History"
    And the UI shows "Download vocabulary"
    And the UI does not show "Update"
    And the UI does not show "Deprecate"

  @ui @AC_SIMPL-18161_AC2 @D34 @D60 @D72 @D114
  Scenario: A list load error shows the decided message and problem detail
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And the API returns status "500" for the next UI request
    When an error occurs while loading the vocabulary list
    Then there is one alert containing "The vocabulary list could not be loaded."
    And the UI shows "Internal Server Error"

  @ui @AC_SIMPL-18163_AC1 @D19 @D23 @D72
  Scenario: Vocabulary list filters update the rows
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And a vocabulary "B" with description "Version one" and changelog "Initial version."
    And vocabulary "B" has status "DEPRECATED"
    And the user is on the Vocabulary list
    When the user chooses "Vocabulary status = Deprecated"
    Then the UI shows vocabulary "B" with status "DEPRECATED"
    And the UI does not show "{A}"
    When the user chooses "Name contains {run}"
    Then the UI shows vocabulary "A" with status "ACTIVE"
    And the UI shows vocabulary "B" with status "DEPRECATED"

  @ui @AC_SIMPL-18163_AC2 @D23 @D50 @D128 @D163
  Scenario: Sortable column buttons reverse the active order and expose aria-sort
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And a vocabulary "B" with description "Version one" and changelog "Initial version."
    And the user is on the Vocabulary list
    When the user clicks "Name"
    Then the vocabulary rows are ordered by "Name" "descending"
    And the sort column "Name" has aria-sort="descending"
    When the user clicks "Status"
    Then the vocabulary rows are ordered by "Status" "ascending"
    And the sort column "Status" has aria-sort="ascending"
    When the user clicks "Status"
    Then the vocabulary rows are ordered by "Status" "descending"

  @ui @AC_SIMPL-18165_AC1 @D5 @D29 @D35
  Scenario: The latest version can be downloaded and reviewed in full
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    And the user is on the Vocabulary list
    When the user chooses "Actions for {A}"
    And the user chooses "Download vocabulary"
    Then the user can download version "2" of vocabulary "A"
    When the user chooses "View vocabulary details"
    Then the UI shows version "2" of vocabulary "A"
    And the UI shows "Version two"
    And the UI shows "Second version."

  @ui @AC_SIMPL-18167_AC1 @D31 @D35 @D60 @D163
  Scenario: History opens Vocabulary details with newest versions first
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    And the user is on the Vocabulary list
    When the user chooses "Actions for {A}"
    And the user chooses "History"
    Then the user is redirected to "/vocabularies/{A}"
    And the UI shows the columns "Version|Status|Date created|Description|Change log|Actions"
    And the version rows are ordered by "Version" "descending"
    And the UI shows "Download"

  @ui @D35
  Scenario: Vocabulary details handles missing history and other load errors differently
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And the API returns status "404" for the next UI request
    When the user opens "/vocabularies/{Missing}"
    Then the UI shows "Vocabulary not found."
    And the UI shows a link "Back to vocabulary list" to "/vocabularies"
    Given the API returns status "500" for the next UI request
    When the user opens "/vocabularies/{Missing}"
    Then there is one alert containing "The version history could not be loaded."
    And the UI shows "Internal Server Error"

  @ui @D35
  Scenario: Vocabulary details fetches further history pages
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And vocabulary "A" has "101" versions
    When the user opens "/vocabularies/{A}"
    Then the UI shows version "101" of vocabulary "A"
    And the UI shows version "1" of vocabulary "A"
    And the version rows are ordered by "Version" "descending"

  @ui @AC_SIMPL-18169_AC1 @D32 @D37 @D60 @D74 @D141
  Scenario: The create form has required fields but no version or change log field
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    Then the form contains the field "Name"
    And the form contains the field "Description"
    And the form contains the field "Vocabulary file"
    And the form does not contain the field "Version"
    And the form does not contain the field "Change log"
    And the required field "Name" has a visible star and aria-required
    And the required field "Description" has a visible star and aria-required
    And the required field "Vocabulary file" has a visible star and aria-required

  @ui @AC_SIMPL-18169_AC2 @D37 @D62 @D76 @D101
  Scenario: Create form validation shows every field error and sends nothing
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And the user is on the Vocabulary list
    When the user chooses "New Vocabulary +"
    And the user submits the form
    Then the field "Name" has an error
    And the field "Description" has an error
    And the field "Vocabulary file" has an error
    And the focus is on "Name"
    And no API request was sent

  @ui @D76 @D62
  Scenario: A browser file larger than 5 MB is a field error and disables Submit
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    When the user opens "/vocabularies/new"
    And the user uploads a file larger than 5 MB
    Then the field "Vocabulary file" has an error
    And the UI shows "The file is larger than 5 MB."
    And the Submit button is disabled

  @ui @AC_SIMPL-18172_AC1 @D33 @D74
  Scenario: The new version form is prefilled with the latest description and content
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    And the user is on the Vocabulary list
    When the user chooses "Actions for {A}"
    And the user chooses "Update"
    Then the user is redirected to "/vocabularies/{A}/versions/new"
    And the UI shows "Version two"
    And the UI shows "{A}.ttl (current content)"
    And the form contains the field "Change log"
    And the required field "Change log" has a visible star and aria-required

  @ui @AC_SIMPL-18172_AC2 @D4 @D14 @D33 @D113 @D180
  Scenario: A valid new version submission opens its selected details panel
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And the user is editing the new version form for vocabulary "A"
    When the user enters "Version two" in "Description"
    And the user enters "Second version." in "Change log"
    And the user submits the form
    Then the user is redirected to "/vocabularies/{A}/versions/2"
    And the UI shows "Version 2 of {A} was created."
    And the selected version row has aria-current="true"
    And version "2" of vocabulary "A" has status "ACTIVE"
    And version "1" of vocabulary "A" has status "DEPRECATED"

  @ui @AC_SIMPL-18172_AC3 @D8 @D24 @D60 @D72 @D114
  Scenario: A failed new version submission shows retry advice and creates nothing
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And the user is editing the new version form for vocabulary "A"
    And the API returns status "500" for the next UI request
    When the user enters "Version two" in "Description"
    And the user enters "Second version." in "Change log"
    And the user submits the form
    Then there is one alert containing "Something went wrong. Retry later or contact support."
    And the UI shows "Internal Server Error"
    And vocabulary "A" has only versions "1"
    And version "1" of vocabulary "A" has status "ACTIVE"

  @ui @AC_SIMPL-18174_AC1 @D3 @D60 @D209
  Scenario: Confirmed vocabulary status changes update the row and show success
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And the user is on the Vocabulary list
    When the user chooses "Actions for {A}"
    And the user chooses "Deprecate"
    Then the dialog "Update vocabulary status" is shown
    And the UI shows "Do you want to deprecate '{A}'?"
    When the user chooses "Confirm"
    Then the API request was sent once
    And the UI shows vocabulary "A" with status "DEPRECATED"
    And the UI shows "Status of {A} changed to Deprecated."

  @ui @D209
  Scenario: Cancelling or escaping the status dialog sends no request
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And the user is on the Vocabulary list
    When the user chooses "Actions for {A}"
    And the user chooses "Deprecate"
    And the user chooses "Cancel"
    Then the dialog "Update vocabulary status" is not shown
    And no API request was sent
    And vocabulary "A" has status "ACTIVE"
    When the user chooses "Actions for {A}"
    And the user chooses "Deprecate"
    And the user presses Escape
    Then no API request was sent
    And vocabulary "A" has status "ACTIVE"

  @ui @AC_SIMPL-18174_AC2 @D24 @D72 @D114
  Scenario: A vocabulary that disappeared before its status change shows 404 feedback
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And the user is on the Vocabulary list
    And the API returns status "404" for the next UI request
    When the user chooses "Actions for {A}"
    And the user chooses "Deprecate"
    And the user chooses "Confirm"
    Then there is one alert containing "Vocabulary not found. The status was not changed."
    And vocabulary "A" has status "ACTIVE"

  @ui @AC_SIMPL-18174_AC3 @D24 @D60 @D72 @D114
  Scenario: A failed status change shows the decided error and leaves status unchanged
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And the user is on the Vocabulary list
    And the API returns status "500" for the next UI request
    When the user chooses "Actions for {A}"
    And the user chooses "Deprecate"
    And the user chooses "Confirm"
    Then there is one alert containing "The vocabulary status could not be updated."
    And the UI shows "Something went wrong. Retry later or contact support."
    And the UI shows "Internal Server Error"
    And vocabulary "A" has status "ACTIVE"

  @ui @AC_SIMPL-18176_AC1 @D16 @D35
  Scenario: A viewer can open history including deprecated versions
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    When the user opens "/vocabularies/{A}"
    Then the UI shows version "1" of vocabulary "A"
    And the UI shows version "2" of vocabulary "A"

  @ui @AC_SIMPL-18176_AC2 @D35 @D36 @D118
  Scenario: Deprecated versions remain visible and labelled in history
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    When the user opens "/vocabularies/{A}"
    Then the UI shows version "1" of vocabulary "A"
    And the UI shows "Deprecated"
    And the UI shows "This version is deprecated."
    And the UI shows a link "Latest ACTIVE version: 2" to "/vocabularies/{A}/versions/2"
    And the UI does not show "This vocabulary is deprecated. Its use is discouraged."

  @ui @AC_SIMPL-18176_AC3 @D27 @D31 @D35
  Scenario: Selecting a deprecated version shows all of its metadata
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    When the user opens "/vocabularies/{A}"
    And the user selects version "1" of vocabulary "A"
    Then the UI shows version "1" of vocabulary "A"
    And the selected version panel shows status "Deprecated"
    And the selected version panel shows description "Version one"
    And the UI shows "Initial version."
    And the UI shows "ga-admin@example.com"
    And the UI shows dates in UTC format
    And the user can download version "1" of vocabulary "A"

  @ui @AC_SIMPL-18178_AC1 @D3 @D36 @D64 @D72 @D115
  Scenario: A deprecated vocabulary has list and details warnings
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has status "DEPRECATED"
    When the user opens "/vocabularies"
    Then the UI shows a warning icon with accessible name "This vocabulary is deprecated. Its use is discouraged."
    When the user opens "/vocabularies/{A}"
    Then the element with role "status" has accessible name "This vocabulary is deprecated. Its use is discouraged."

  @ui @AC_SIMPL-18189_AC1 @AC_SIMPL-18189_AC2 @AC_SIMPL-18189_AC3 @D7 @D14 @D74 @D180
  Scenario: The UI assigns and displays the next version without a version field
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And the user is editing the new version form for vocabulary "A"
    Then the form does not contain the field "Version"
    And the UI shows "Submitting creates version 2 and deprecates every older ACTIVE version."
    When the user enters "Version two" in "Description"
    And the user enters "Second version." in "Change log"
    And the user submits the form
    Then the user is redirected to "/vocabularies/{A}/versions/2"
    And the UI shows "Version 2 of {A} was created."

  @ui @AC_SIMPL-18191_AC1 @D4 @D35
  Scenario: History shows the new version ACTIVE and every older version DEPRECATED
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And the user is editing the new version form for vocabulary "A"
    When the user enters "Version two" in "Description"
    And the user enters "Second version." in "Change log"
    And the user submits the form
    And the user opens "/vocabularies/{A}"
    Then the UI shows version "2" of vocabulary "A"
    And the UI shows version "1" of vocabulary "A"
    And version "2" of vocabulary "A" has status "ACTIVE"
    And version "1" of vocabulary "A" has status "DEPRECATED"

  @ui @AC_SIMPL-18452_AC1 @D35 @D163
  Scenario: A selected version opens its own details route and panel
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    When the user opens "/vocabularies/{A}"
    And the user selects version "1" of vocabulary "A"
    Then the user is redirected to "/vocabularies/{A}/versions/1"
    And the selected version row has aria-current="true"
    And the UI shows version "1" of vocabulary "A"

  @ui @AC_SIMPL-18452_AC2 @D29 @D70
  Scenario: Download from a selected version returns that version's content
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And vocabulary "A" has a new version with description "Version two" and changelog "Second version."
    When the user opens "/vocabularies/{A}/versions/1"
    And the user chooses "Download"
    Then the download contains the content of version "1" of vocabulary "A"

  @ui @D34 @D115 @D177
  Scenario: Server paging uses 20 rows and decided page controls
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And "21" vocabularies with prefix "Page"
    When the user opens "/vocabularies"
    And the user chooses "Name contains {run}"
    Then the UI shows "20" vocabulary rows
    And the UI shows "Previous page"
    And the UI shows "Next page"
    And the UI shows "Page 1 of 2"
    When the user chooses "Next page"
    Then the UI shows "Page 2 of 2"
    And the UI shows "1" vocabulary rows

  @ui @D34 @D177
  Scenario: A filter with no matches shows the empty state and no page counter
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    When the user opens "/vocabularies"
    And the user chooses "Name contains {run}NoMatch"
    Then the UI shows "No vocabularies found."
    And the UI does not show "Page 1 of"

  @ui @D210 @D18 @D31
  Scenario: The External vocabularies screen supports registration, download and removal
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And an external vocabulary "E" with namespace "https://example.com/{run}/ui#"
    When the user opens "/external-vocabularies"
    Then the UI shows the columns "Name|Namespace URI|Alias URIs|Description|Created by|Date created"
    And the UI shows "Register external vocabulary +"
    And the UI shows "Download"
    When the user chooses "Download for {E}"
    Then the download contains the content of external vocabulary "E"
    When the user chooses "Register external vocabulary +"
    Then the user is redirected to "/external-vocabularies/new"
    And the form contains the field "Name"
    And the form contains the field "Namespace URI"
    And the form contains the field "Alias URIs"
    And the form contains the field "Description"
    And the form contains the field "Vocabulary file"
    When the user enters "{F}" in "Name"
    And the user enters "https://example.com/{run}/ui-registered#" in "Namespace URI"
    And the user enters "Registered through UI" in "Description"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/ui-registered#> .
      ex:s ex:p ex:o .
      """
    And the user submits the form
    Then the UI shows "External vocabulary {F} was registered."
    When the user opens "/external-vocabularies"
    And the user chooses "Remove for {E}"
    Then a confirmation dialog is shown
    And the UI shows "Do you want to remove '{E}'?"
    When the user chooses "Confirm"
    Then the UI shows "External vocabulary {E} was removed."

  @ui @D210 @D18
  Scenario: A viewer does not see external registration or removal actions
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    And an external vocabulary "E" with namespace "https://example.com/{run}/viewer#"
    When the user opens "/external-vocabularies"
    Then the UI does not show "Register external vocabulary +"
    And the UI does not show "Remove"
    And the UI shows "Download"

  @ui @a11y @Q6 @NFR-10 @D75 @D141
  Scenario Outline: Main pages have no axe violations and every action is keyboard reachable
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    When the user opens "<route>"
    Then the UI has no accessibility violations on "<route>"
    And every action is reachable by keyboard
    Examples:
      | route                     |
      | /vocabularies             |
      | /vocabularies/{A}         |
      | /vocabularies/new         |
      | /vocabularies/{A}/versions/new |
      | /external-vocabularies         |
      | /external-vocabularies/new     |

  @ui @D123
  Scenario: The UI sends the decided Content-Security-Policy
    Given a Governance Authority user is logged in to the UI as "ga-viewer"
    When the user opens "/vocabularies"
    Then the response header "Content-Security-Policy" contains "default-src 'self'"
    And the Content-Security-Policy allows connections to itself and "{identityProviderOrigin}"
    And the Content-Security-Policy allows no inline scripts or styles
    And the response header "Content-Security-Policy" contains "frame-ancestors 'none'"

  @ui @D37 @D161
  Scenario: A duplicate name alert shows the API detail and keeps the create form values
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    When the user opens "/vocabularies/new"
    And the user enters "{A}" in "Name"
    And the user enters "Duplicate description" in "Description"
    And the user uploads this vocabulary content
      """
      @prefix ex: <https://example.com/{run}/duplicate-ui#> .
      ex:s ex:p ex:o .
      """
    And the user submits the form
    Then there is one alert containing "Vocabulary with name '{A}' already exists."
    And the form still contains the value "Duplicate description"
    And the user remains on "/vocabularies/new"

  @ui @D33 @D46 @D161
  Scenario: An identical version alert shows the API detail and keeps the new version form values
    Given a Governance Authority user is logged in to the UI as "ga-admin"
    And a vocabulary "A" with description "Version one" and changelog "Initial version."
    And the user is editing the new version form for vocabulary "A"
    When the user enters "Another changelog." in "Change log"
    And the user submits the form
    Then there is one alert containing "Version 1 of vocabulary '{A}' already has this content and description."
    And the form still contains the value "Version one"
    And the form still contains the value "Another changelog."
    And the user remains on "/vocabularies/{A}/versions/new"
    And vocabulary "A" has only versions "1"
