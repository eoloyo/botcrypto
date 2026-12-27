Feature: Vocabulary Management UI (scenarios for step 60 browser steps)

  @ui @AC_SIMPL-18161_AC1 @D100 @D159 @D23 @D35 @D75
  Scenario: The vocabulary list shows the decided columns and row actions
    Given a vocabulary named "UiListRow" exists
    And I am signed in to the UI as "ga-viewer"
    When I open the vocabulary list in the UI
    Then the UI shows the columns "Name, Status, Description, Creator, Date created, Last updated, Actions"
    And the UI shows a sortable button for the columns "Name, Status, Date created, Last updated"
    And the UI shows the action menu "Actions for <Name>" with "View vocabulary details" and "Download vocabulary"

  @ui @AC_SIMPL-18161_AC2 @D34 @D60 @D72 @D114
  Scenario: A load error on the vocabulary list shows the decided message and detail
    Given I am signed in to the UI as "ga-viewer"
    When the vocabulary list request fails with a 500 in the UI
    Then the UI shows "The vocabulary list could not be loaded." with the problem detail in one alert

  @ui @AC_SIMPL-18163_AC1 @D19 @D72
  Scenario: The list filters by name and vocabulary status
    Given a vocabulary named "UiShaclMatch" exists
    And a vocabulary named "UiDeprecatedFilter" exists
    And vocabulary "UiDeprecatedFilter" has status "DEPRECATED"
    And I am signed in to the UI as "ga-viewer"
    When I filter the vocabulary list by name contains "shacl" in the UI
    Then the UI requests the list with the typed name filter and shows only matching rows
    When I filter the vocabulary list by status "DEPRECATED" in the UI
    Then the UI shows only deprecated vocabularies

  @ui @AC_SIMPL-18163_AC2 @D23 @D50 @D163
  Scenario: Clicking a sortable column sorts and marks the direction
    Given a vocabulary named "UiSortA" exists
    And a vocabulary named "UiSortB" exists
    And I am signed in to the UI as "ga-viewer"
    When I click the sortable column "Name" in the UI
    Then the UI sorts by name descending because Name is the default ascending sort
    And the UI marks the th with aria-sort "descending" and the button with a descending direction marker

  @ui @AC_SIMPL-18165_AC1 @D29 @D35 @D72
  Scenario: The download action downloads the newest version of a vocabulary
    Given a vocabulary named "UiDownload" exists with 2 versions
    And I am signed in to the UI as "ga-viewer"
    When I choose "Download vocabulary" for "UiDownload" in the UI
    Then the UI downloads the latest version content as a Turtle file
    When I choose "View vocabulary details" for "UiDownload" in the UI
    Then the UI shows the latest version metadata with version, status, date created, creator, description, change log and content link

  @ui @AC_SIMPL-18167_AC1 @D35 @D72
  Scenario: History opens the vocabulary details page with all version columns
    Given a vocabulary named "UiHistory" exists with 3 versions
    And I am signed in to the UI as "ga-viewer"
    When I choose "History" for "UiHistory" in the UI
    Then the UI redirects to the vocabulary details page of "UiHistory"
    And the UI shows the header with name "<Name>", vocabulary status "ACTIVE" and the latest version description
    And the UI shows versions newest first with columns "Version, Status, Date created, Description, Change log, Actions"
    And the UI loads versions with pageSize 100 and fetches further pages when total is higher

  @ui @AC_SIMPL-18169_AC1 @D32 @D60 @D74 @D141
  Scenario: The creation form shows required fields and no version or changelog field
    Given I am signed in to the UI as "ga-admin"
    When I open "/vocabularies/new" in the UI
    Then the UI shows required fields "Name, Description, Vocabulary file" with visible required markers
    And the UI shows no version or change log field

  @ui @AC_SIMPL-18169_AC2 @D37 @D62 @D101 @D161
  Scenario: Creation form validation shows errors and sends nothing on invalid input
    Given I am signed in to the UI as "ga-admin"
    When I submit the creation form with invalid fields in the UI
    Then the UI shows every field error under its field and sends no request

  @ui @AC_SIMPL-18172_AC1 @D33 @D60 @D74
  Scenario: The update form is prefilled with the latest version data and content
    Given a vocabulary named "UiUpdateForm" exists
    And I am signed in to the UI as "ga-admin"
    When I open the update form for "UiUpdateForm" in the UI
    Then the UI shows the latest description prefilled and "<Name>.ttl (current content)" attached
    And the UI shows an empty required change log field

  @ui @AC_SIMPL-18172_AC2 @D14 @D113 @D180
  Scenario: Submitting the update form creates a new ACTIVE version and confirms it
    Given a vocabulary named "UiNewVersion" exists
    And I am signed in to the UI as "ga-admin"
    When I submit the update form for "UiNewVersion" with valid data in the UI
    Then the UI opens the details page with the new version selected
    And the UI shows the creation notification and the new version is ACTIVE while older versions are DEPRECATED

  @ui @AC_SIMPL-18172_AC3 @D14 @D24 @D60
  Scenario: A 500 during version creation shows an error and creates no version
    Given a vocabulary named "UiVersionError" exists
    And I am signed in to the UI as "ga-admin"
    When the version creation request returns 500 in the UI
    Then the UI shows an alert that the operation failed and advises retry or support
    And the UI creates no new version

  @ui @AC_SIMPL-18174_AC1 @D60 @D209
  Scenario: Changing vocabulary status asks for confirmation and shows the success message
    Given a vocabulary named "UiStatus" exists
    And I am signed in to the UI as "ga-admin"
    When I choose "Deprecate" for "UiStatus" in the UI
    Then the UI shows the dialog "Update vocabulary status" with "Do you want to deprecate '<Name>'?", buttons "Confirm" and "Cancel", and initial focus on "Cancel"
    When I press Escape in the status dialog in the UI
    Then the UI closes the dialog and sends no PATCH and the status remains ACTIVE
    When I choose "Deprecate" for "UiStatus" in the UI
    And I close the status dialog in the UI
    Then the UI closes the dialog and sends no PATCH and the status remains ACTIVE
    When I choose "Deprecate" for "UiStatus" in the UI
    And I cancel the status dialog in the UI
    Then the UI closes the dialog and sends no PATCH and the status remains ACTIVE
    When I choose "Deprecate" for "UiStatus" and confirm by keyboard in the UI
    Then the UI shows "Status of <Name> changed to Deprecated."

  @ui @AC_SIMPL-18174_AC2 @D24 @D72
  Scenario: A status change for a missing vocabulary shows not found and changes nothing
    Given a vocabulary named "UiStatusMissing" exists
    And I am signed in to the UI as "ga-admin"
    When the status change request for "UiStatusMissing" returns 404 in the UI
    Then the UI shows "Vocabulary not found. The status was not changed." and keeps the status

  @ui @AC_SIMPL-18174_AC3 @D72 @D114 @D161
  Scenario: A failed status change shows the decided error alert and keeps the status
    Given a vocabulary named "UiStatusError" exists
    And I am signed in to the UI as "ga-admin"
    When the status change request for "UiStatusError" returns 500 in the UI
    Then the UI shows "The vocabulary status could not be updated." with one alert and keeps the status

  @ui @AC_SIMPL-18176_AC1 @D16 @D35 @D163
  Scenario: A user with a read role views deprecated versions
    Given a vocabulary named "UiDeprecatedView" exists with 2 versions
    And I am signed in to the UI as "ga-viewer"
    When I open the version history of "UiDeprecatedView" in the UI
    Then the UI shows the deprecated version alongside the active version

  @ui @AC_SIMPL-18176_AC2 @D35 @D163
  Scenario: Deprecated versions are displayed and labelled as DEPRECATED
    Given a vocabulary named "UiDeprecatedLabel" exists with 2 versions
    And I am signed in to the UI as "ga-viewer"
    When I open the version history of "UiDeprecatedLabel" in the UI
    Then the UI labels version 1 as Deprecated and version 2 as Active

  @ui @AC_SIMPL-18176_AC3 @D35 @D75 @D163
  Scenario: Selecting a deprecated version shows its metadata
    Given a vocabulary named "UiDeprecatedMeta" exists with 2 versions
    And I am signed in to the UI as "ga-viewer"
    When I select version "1" of "UiDeprecatedMeta" in the UI
    Then the UI shows the version panel with version, status, date created, creator, description, change log and Download

  @ui @AC_SIMPL-18178_AC1 @D36 @D72 @D115
  Scenario: A deprecated vocabulary shows a warning in the list and details banner
    Given a vocabulary named "UiDeprecatedWarning" exists
    And vocabulary "UiDeprecatedWarning" has status "DEPRECATED"
    And I am signed in to the UI as "ga-viewer"
    When I open the vocabulary list in the UI
    Then the UI shows the warning "This vocabulary is deprecated. Its use is discouraged." for "UiDeprecatedWarning"
    When I open the details of "UiDeprecatedWarning" in the UI
    Then the UI shows a status banner with "This vocabulary is deprecated. Its use is discouraged."

  @ui @AC_SIMPL-18180_AC1 @D13 @D60 @D200
  Scenario: Choosing a file in the UI triggers the browser syntax check
    Given I am signed in to the UI as "ga-admin"
    When I choose a vocabulary file in the create form in the UI
    Then the UI checks syntax and shows either the syntax error with line or "Syntax check passed."

  @ui @AC_SIMPL-18180_AC2 @D9 @D13
  Scenario: Submitting a new vocabulary triggers server validation
    Given I am signed in to the UI as "ga-admin"
    When I submit a new vocabulary in the UI
    Then the UI sends the create request and shows its validation result

  @ui @AC_SIMPL-18180_AC3 @D9 @D33
  Scenario: Submitting a new version triggers server validation
    Given a vocabulary named "UiValidateVersion" exists
    And I am signed in to the UI as "ga-admin"
    When I submit a new version of "UiValidateVersion" in the UI
    Then the UI sends the new version request and shows its validation result

  @ui @AC_SIMPL-18180_AC4 @D14 @D90 @D109
  Scenario: A valid file shows the successful validation message and allows proceeding
    Given I am signed in to the UI as "ga-admin"
    When I submit a valid vocabulary file in the UI
    Then the UI shows the successful validation confirmation and allows completion

  @ui @AC_SIMPL-18180_AC5 @D13 @D60 @D90
  Scenario: Syntax errors show their location and block completion
    Given I am signed in to the UI as "ga-admin"
    When I choose a file with syntax errors in the create form in the UI
    Then the UI shows the syntax error with its line and disables Submit

  @ui @AC_SIMPL-18180_AC6 @D90 @D109
  Scenario: Structure errors show their location and block completion
    Given I am signed in to the UI as "ga-admin"
    When I submit a file with semantic errors in the UI
    Then the UI shows a validation report with each semantic error and its location and blocks completion

  @ui @AC_SIMPL-18180_AC7 @D90 @D109
  Scenario: Multiple validation errors are shown in one response
    Given I am signed in to the UI as "ga-admin"
    When I submit a file with multiple semantic errors in the UI
    Then the UI shows every error in one report with the count alert

  @ui @AC_SIMPL-18180_AC8 @D90 @D109
  Scenario: The form prevents continuation until blocking validation errors are fixed
    Given I am signed in to the UI as "ga-admin"
    When I submit a file with validation errors in the UI
    Then the UI keeps the form open and blocks creation until the errors are resolved

  @ui @AC_SIMPL-18182_AC1 @D9
  Scenario: Semantic validation runs after syntax validation on submit
    Given I am signed in to the UI as "ga-admin"
    When I submit a syntactically valid file in the UI
    Then the UI receives the server semantic validation result

  @ui @AC_SIMPL-18182_AC2 @D9 @D14
  Scenario: A semantically valid vocabulary is accepted in the UI
    Given I am signed in to the UI as "ga-admin"
    When I submit a semantically valid vocabulary in the UI
    Then the UI shows success and no semantic errors

  @ui @AC_SIMPL-18182_AC3 @D14 @D90 @D109
  Scenario: A semantically invalid vocabulary shows a structured report in the UI
    Given I am signed in to the UI as "ga-admin"
    When I submit a semantically invalid vocabulary in the UI
    Then the UI shows the validation report region with every issue and its location

  @ui @AC_SIMPL-18184_AC4 @D11 @D14 @D36 @D64
  Scenario: Selecting a deprecated version shows a warning and recommends the latest active version
    Given a vocabulary named "UiDeprecatedTarget" exists with 2 versions
    And a vocabulary named "UiDeprecatedConsumer" exists
    And I am signed in to the UI as "ga-admin"
    When I submit a new version of "UiDeprecatedConsumer" referencing version 1 of "UiDeprecatedTarget" in the UI
    Then the UI navigates to the details route for version 2 of "UiDeprecatedConsumer"
    And the UI shows "Version 2 of <Name> was created."
    And the UI shows the warnings panel with "Referenced internal vocabulary '<Name>' version 1 is deprecated. Use version 2, the latest ACTIVE version."
    And the UI shows the warning location "prefix 'dep' -> '<contentBase>/content/<Name>/versions/1#'"

  @ui @AC_SIMPL-18186_AC1 @D6
  Scenario: A validated creation becomes ACTIVE in the UI without a publish step
    Given I am signed in to the UI as "ga-admin"
    When I create a valid vocabulary in the UI
    Then the UI shows it as Active with no separate publish action

  @ui @AC_SIMPL-18189_AC1 @D7
  Scenario: The UI assigns the next version number on creation
    Given a vocabulary named "UiAutoVersion" exists
    And I am signed in to the UI as "ga-admin"
    When I create a new version of "UiAutoVersion" in the UI
    Then the UI sends no version number and stores the next version 2

  @ui @AC_SIMPL-18189_AC2 @D7 @D33
  Scenario: The update form has no manual version field
    Given a vocabulary named "UiNoVersionField" exists
    And I am signed in to the UI as "ga-admin"
    When I open the update form for "UiNoVersionField" in the UI
    Then the UI shows no version input field

  @ui @AC_SIMPL-18189_AC3 @D14 @D180
  Scenario: The success notification shows the assigned version number
    Given a vocabulary named "UiVersionFeedback" exists
    And I am signed in to the UI as "ga-admin"
    When I create a new version of "UiVersionFeedback" in the UI
    Then the UI shows "Version 2 of <Name> was created."

  @ui @AC_SIMPL-18191_AC1 @D4 @D36
  Scenario: A new version is ACTIVE and previous versions are DEPRECATED in the UI
    Given a vocabulary named "UiAutoDeprecate" exists with 2 versions
    And I am signed in to the UI as "ga-admin"
    When I open the version history of "UiAutoDeprecate" in the UI
    Then the UI shows the newest version ACTIVE and the older versions DEPRECATED

  @ui @AC_SIMPL-18193_AC1 @D14 @D90
  Scenario: A valid submission shows confirmation and completes in the UI
    Given I am signed in to the UI as "ga-admin"
    When I submit a valid vocabulary in the UI
    Then the UI confirms successful validation and completes the flow

  @ui @AC_SIMPL-18193_AC2 @D14 @D90 @D109
  Scenario: A submission with validation errors shows the structured report and blocks completion
    Given I am signed in to the UI as "ga-admin"
    When I submit an invalid vocabulary in the UI
    Then the UI shows the structured validation report with detail and location and blocks completion

  @ui @AC_SIMPL-18195_AC1 @D16 @D18
  Scenario: An admin user sees all vocabulary management actions
    Given a vocabulary named "UiRoleRow" exists
    And I am signed in to the UI as "ga-admin"
    When I open the vocabulary list in the UI
    Then the UI shows "New Vocabulary +", "Update" and the status change action

  @ui @AC_SIMPL-18195_AC2 @D18
  Scenario: A user without the admin role does not see restricted actions
    Given a vocabulary named "UiRoleRow" exists
    And I am signed in to the UI as "ga-viewer"
    When I open the vocabulary list in the UI
    Then the UI hides "New Vocabulary +", "Update" and the status change action
    And the UI shows "You are not authorized to perform this action." when opening the create form directly

  @ui @AC_SIMPL-18195_AC3 @D18
  Scenario: An unauthenticated user is sent to the login page
    Given I am not signed in to the UI
    When I open the vocabulary list in the UI
    Then the UI redirects to the Keycloak login page

  @ui @AC_SIMPL-18452_AC1 @D35 @D163
  Scenario: Selecting a version in the details page opens its panel
    Given a vocabulary named "UiSelectVersion" exists with 2 versions
    And I am signed in to the UI as "ga-viewer"
    When I select the version link for version "1" of "UiSelectVersion" in the UI
    Then the UI selects that version and marks its row aria-current "true"

  @ui @AC_SIMPL-18452_AC2 @D29 @D35
  Scenario: Downloading a selected version gives that version's Turtle file
    Given a vocabulary named "UiDownloadVersion" exists with 2 versions
    And I am signed in to the UI as "ga-viewer"
    When I select version "1" of "UiDownloadVersion" and choose Download in the UI
    Then the UI downloads "<Name>-v1.ttl"

  @ui @AC_SIMPL-18559_AC1 @D36 @D64 @D118
  Scenario: A deprecated version with a newer active version shows the warning and link
    Given a vocabulary named "UiHistWarn" exists with 2 versions
    And I am signed in to the UI as "ga-viewer"
    When I open the version panel for version "1" of "UiHistWarn" in the UI
    Then the UI shows "This version is deprecated." and the link "Latest ACTIVE version: 2"

  @ui @AC_SIMPL-18559_AC2 @D36 @D64
  Scenario: A deprecated version without an active version shows only the warning
    Given a vocabulary named "UiHistNoActive" exists with 1 versions
    And version 1 of vocabulary "UiHistNoActive" has status "DEPRECATED"
    And I am signed in to the UI as "ga-viewer"
    When I open the version panel for version "1" of "UiHistNoActive" in the UI
    Then the UI shows "This version is deprecated." and no "Latest ACTIVE version" line

  @ui @D210 @D41 @D30 @D37 @D56 @D209
  Scenario: The external vocabularies screen lists, registers and removes external vocabularies
    Given an external vocabulary named "UiExtExisting" exists with namespaceUri "https://example.org/{run}/ui-ext-existing"
    And I am signed in to the UI as "ga-admin"
    When I open "/external-vocabularies" in the UI
    Then the UI shows the menu item "External vocabularies" after "Vocabularies"
    And the UI shows columns "Name, Namespace URI, Alias URIs, Description, Created by, Date created" in name order
    And the UI shows the button "Register external vocabulary +" and "Download" and "Remove" actions
    When I register an external vocabulary with valid fields in the UI
    Then the UI shows "External vocabulary <Name> was registered."
    When I remove an external vocabulary and confirm the dialog in the UI
    Then the UI shows "Do you want to remove '<Name>'?" and "External vocabulary <Name> was removed."

  @ui @D123 @Q6
  Scenario: The UI sends the decided Content-Security-Policy header
    Given I am signed in to the UI as "ga-viewer"
    When I open the vocabulary list in the UI
    Then the UI sends Content-Security-Policy "default-src 'self'; connect-src 'self' <identityProviderUrl>; frame-ancestors 'none'" with no inline scripts or styles


  @ui @D34 @Q6
  Scenario: The vocabulary list shows the decided empty state
    Given I am signed in to the UI as "ga-viewer"
    When the vocabulary list request returns an empty successful response in the UI
    Then the UI shows "No vocabularies found."

  @ui @a11y @Q6 @NFR-10
  Scenario: Axe finds no violations on the list, details and both form pages
    Given I am signed in to the UI as "ga-admin"
    When I run axe on the vocabulary list, vocabulary details, creation form and update form in the UI
    Then the UI reports no axe violations and the incomplete results are reviewed manually

  @ui @Q6
  Scenario: Every UI action is reachable and operable by keyboard
    Given I am signed in to the UI as "ga-admin"
    When I traverse the list, details, creation form, update form, status dialog and external vocabularies actions by keyboard in the UI
    Then the UI shows every action receives focus, opens by keyboard and can be confirmed or cancelled by keyboard

  @ui @a11y @Q6 @NFR-10
  Scenario: Axe finds no violations on the vocabulary list page
    Given I am signed in to the UI as "ga-admin"
    When I run an axe check on the vocabulary list in the UI
    Then the UI reports no axe violations

  @ui @a11y @Q6 @NFR-10
  Scenario: Axe finds no violations on the vocabulary details page
    Given a vocabulary named "UiAxeDetails" exists
    And I am signed in to the UI as "ga-admin"
    When I run an axe check on the details page of "UiAxeDetails" in the UI
    Then the UI reports no axe violations

  @ui @a11y @Q6 @NFR-10
  Scenario: Axe finds no violations on the creation form page
    Given I am signed in to the UI as "ga-admin"
    When I run an axe check on the creation form in the UI
    Then the UI reports no axe violations

  @ui @a11y @Q6 @NFR-10
  Scenario: Axe finds no violations on the update form page
    Given a vocabulary named "UiAxeUpdate" exists
    And I am signed in to the UI as "ga-admin"
    When I run an axe check on the update form of "UiAxeUpdate" in the UI
    Then the UI reports no axe violations

  @ui @a11y @Q6 @NFR-10
  Scenario: Axe finds no violations on the external vocabularies page
    Given I am signed in to the UI as "ga-admin"
    When I run an axe check on the external vocabularies screen in the UI
    Then the UI reports no axe violations
