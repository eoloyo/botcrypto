@ui @MACH-04
Feature: Status changes, access control and external vocabularies in the UI

  @AC_SIMPL-18174_AC1 @D4 @D60 @D209 @DDD-04 @DDD-05
  Scenario: Confirmed status changes show the new status and notification
    Given a vocabulary "Status{run}" exists
    And I am signed in to the UI as "ga-admin"
    When I filter the UI list by name "{run}"
    And I choose the UI row action "Deprecate" for "Status{run}"
    Then the UI dialog "Update vocabulary status" is visible
    And the UI dialog contains "Do you want to deprecate 'Status{run}'?"
    And the UI button "Cancel" has focus
    When I click the UI button "Confirm"
    Then the UI status contains "Status of Status{run} changed to Deprecated."
    And the UI row for "Status{run}" shows "Deprecated"
    And the UI vocabulary "Status{run}" has status "DEPRECATED"
    When I choose the UI row action "Activate" for "Status{run}"
    Then the UI dialog contains "Do you want to activate 'Status{run}'?"
    When I click the UI button "Confirm"
    Then the UI status contains "Status of Status{run} changed to Active."
    And the UI row for "Status{run}" shows "Active"
    And the UI vocabulary "Status{run}" has status "ACTIVE"

  @D209 @Q6 @negative
  Scenario Outline: Cancelling a status dialog sends no request
    Given a vocabulary "Cancel{run}" exists
    And I am signed in to the UI as "ga-admin"
    When I filter the UI list by name "{run}"
    And I choose the UI row action "Deprecate" for "Cancel{run}"
    And I dismiss the UI dialog with "<method>"
    Then there is no UI dialog
    And no UI API "PATCH" request was sent
    And the UI vocabulary "Cancel{run}" has status "ACTIVE"

    Examples:
      | method  |
      | Cancel  |
      | Escape  |
      | Close   |

  @AC_SIMPL-18174_AC2 @D24 @D72 @D114 @negative
  Scenario: A missing vocabulary status change shows one alert and changes nothing
    Given a vocabulary "Gone{run}" exists
    And I am signed in to the UI as "ga-admin"
    And the UI API "PATCH" "/vocabularies/Gone{run}" answers 404 with detail "Vocabulary with name 'Gone{run}' was not found."
    When I filter the UI list by name "{run}"
    And I choose the UI row action "Deprecate" for "Gone{run}"
    And I click the UI button "Confirm"
    Then the UI alert contains all of "Vocabulary not found. The status was not changed.|Vocabulary with name 'Gone{run}' was not found."
    And there is 1 UI alert
    And the UI row for "Gone{run}" shows "Active"
    And the UI vocabulary "Gone{run}" has status "ACTIVE"

  @AC_SIMPL-18174_AC3 @D24 @D60 @D72 @D114 @negative
  Scenario: A failed status change shows retry advice and keeps the old status
    Given a vocabulary "StatusError{run}" exists
    And I am signed in to the UI as "ga-admin"
    And the UI API "PATCH" "/vocabularies/StatusError{run}" answers 500 with detail "Status store failure"
    When I filter the UI list by name "{run}"
    And I choose the UI row action "Deprecate" for "StatusError{run}"
    And I click the UI button "Confirm"
    Then the UI alert contains all of "The vocabulary status could not be updated.|Something went wrong. Retry later or contact support.|Status store failure"
    And there is 1 UI alert
    And the UI row for "StatusError{run}" shows "Active"
    And the UI vocabulary "StatusError{run}" has status "ACTIVE"

  @AC_SIMPL-18195_AC2 @D16 @D18 @negative
  Scenario: A viewer has read actions but no restricted actions or form access
    Given a vocabulary "Viewer{run}" exists
    And I am signed in to the UI as "ga-viewer"
    Then there is no UI button "New Vocabulary +"
    When I filter the UI list by name "{run}"
    And I open the UI row actions for "Viewer{run}"
    Then the UI row actions are "View vocabulary details,History,Download vocabulary"
    When I open the UI path "/vocabularies/new"
    Then the UI shows text "You are not authorized to perform this action."
    When I open the UI path "/vocabularies/Viewer{run}/versions/new"
    Then the UI shows text "You are not authorized to perform this action."

  @D16 @D18 @negative
  Scenario: A user with neither role receives the authorization message
    Given I am signed in to the UI as "ga-norole"
    Then the UI alert contains "You are not authorized to perform this action."

  @AC_SIMPL-18195_AC3 @D18 @negative
  Scenario: An anonymous user is sent to authenticate
    When I open the UI path "/vocabularies"
    Then UI authentication is required

  @Q6 @D209 @NFR-10
  Scenario: The status dialog is operable by keyboard
    Given a vocabulary "Keyboard{run}" exists
    And I am signed in to the UI as "ga-admin"
    When I filter the UI list by name "{run}"
    And I focus the UI button "Actions for Keyboard{run}"
    And I press the UI key "Enter"
    And I press the UI key "ArrowDown"
    And I press the UI key "ArrowDown"
    And I press the UI key "ArrowDown"
    And I press the UI key "ArrowDown"
    And I press the UI key "ArrowDown"
    And I press the UI key "Enter"
    Then the UI dialog "Update vocabulary status" is visible
    And the UI button "Cancel" has focus
    When I press the UI key "Escape"
    Then there is no UI dialog
    And no UI API "PATCH" request was sent

  @D210
  Scenario: The external vocabulary list has decided columns and admin actions
    Given an external vocabulary "External{run}" exists with namespace "https://example.org/{run}/namespace"
    And I am signed in to the UI as "ga-admin"
    When I open the UI path "/external-vocabularies"
    And I find the UI row for "External{run}"
    Then the UI external columns are "Name,Namespace URI,Alias URIs,Description,Created by,Date created,Actions"
    And the UI row for "External{run}" shows "External{run},https://example.org/{run}/namespace,External description,ga-admin@example.com"
    And the UI row button "Download" for "External{run}" is visible
    And the UI row button "Remove" for "External{run}" is visible
    And the UI button "Register external vocabulary +" is visible

  @D13 @D37 @D56 @D75 @D141 @D210
  Scenario: An administrator registers an external vocabulary
    Given I am signed in to the UI as "ga-admin"
    When I open the UI path "/external-vocabularies"
    And I click the UI button "Register external vocabulary +"
    Then the UI path is "/external-vocabularies/new"
    And the UI required fields are "Name,Namespace URI,Vocabulary file"
    When I fill the UI field "Name" with "Registered{run}"
    And I fill the UI field "Namespace URI" with "https://example.org/{run}/registered"
    And I fill the UI field "Alias URIs" with "https://example.org/{run}/alias-one\nhttps://example.org/{run}/alias-two"
    And I fill the UI field "Description" with "Registered through UI"
    And I upload a valid UI Turtle file
    And I click the UI button "Submit"
    Then the UI status contains "External vocabulary Registered{run} was registered."
    And the UI external vocabulary "Registered{run}" exists with namespace "https://example.org/{run}/registered" and 2 aliases

  @D209 @D210
  Scenario: Removing an external vocabulary requires confirmation
    Given an external vocabulary "RemoveExternal{run}" exists with namespace "https://example.org/{run}/remove"
    And I am signed in to the UI as "ga-admin"
    When I open the UI path "/external-vocabularies"
    And I find the UI row for "RemoveExternal{run}"
    And I click the UI row button "Remove" for "RemoveExternal{run}"
    Then the UI dialog contains "Do you want to remove 'RemoveExternal{run}'?"
    When I click the UI button "Cancel"
    Then no UI API "DELETE" request was sent
    When I click the UI row button "Remove" for "RemoveExternal{run}"
    And I click the UI button "Confirm"
    Then the UI status contains "External vocabulary RemoveExternal{run} was removed."
    And the UI external vocabulary "RemoveExternal{run}" does not exist

  @AC_SIMPL-18195_AC2 @D18 @D210 @negative
  Scenario: A viewer can download but cannot register or remove external vocabularies
    Given an external vocabulary "ViewerExternal{run}" exists with namespace "https://example.org/{run}/viewer"
    And I am signed in to the UI as "ga-viewer"
    When I open the UI path "/external-vocabularies"
    And I find the UI row for "ViewerExternal{run}"
    Then there is no UI button "Register external vocabulary +"
    And the UI row button "Download" for "ViewerExternal{run}" is visible
    And there is no UI row button "Remove" for "ViewerExternal{run}"
    When I open the UI path "/external-vocabularies/new"
    Then the UI shows text "You are not authorized to perform this action."

  @a11y @Q6 @D123 @D210 @NFR-10
  Scenario: The external vocabulary list has no WCAG 2.1 AA axe violations
    Given I am signed in to the UI as "ga-admin"
    When I open the UI path "/external-vocabularies"
    And I run the axe accessibility check

  @a11y @Q6 @D123 @D141 @D210 @NFR-10
  Scenario: The external registration form has no WCAG 2.1 AA axe violations
    Given I am signed in to the UI as "ga-admin"
    When I open the UI path "/external-vocabularies/new"
    And I run the axe accessibility check
