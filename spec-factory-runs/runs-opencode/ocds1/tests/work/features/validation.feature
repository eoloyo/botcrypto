Feature: Turtle syntax, semantic validation and validation warnings

  @AC_SIMPL-18181_AC1 @AC_SIMPL-18183_AC1 @AC_SIMPL-18194_AC2 @D6 @D9 @D10 @D14
  Scenario: Valid syntax and semantics proceed to creation without a separate validation status
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with description "Valid vocabulary" and changelog "Initial version." and valid content
    Then the response status is "201"
    And the response field "status" is "ACTIVE"
    And the response field "validationWarnings" is an empty array
    And the response does not contain the field "validationStatus"

  @AC_SIMPL-18181_AC2 @AC_SIMPL-18194_AC1 @D8 @D9 @D10 @D48 @D65 @negative @BLG-err-problem @API-45
  Scenario: Syntax failure returns one located issue and does not run semantic validation
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with description "Invalid vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:A}> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "literal" .
      this is not valid Turtle [[[
      """
    Then the response status is "400"
    And the problem has one issue with in "body" and name "vocabularyFile"
    And the issue type is "urn:problem-type:belgif:input-validation:invalidInput"
    And the issue detail starts with "Encountered invalid Turtle syntax"
    And the issue location is a line with an optional column
    And vocabulary "A" is absent from the list

  @AC_SIMPL-18181_AC2 @D4 @D8 @D9 @D48 @negative @BLG-err-problem @API-45
  Scenario: Syntax failure on a new version deprecates nothing
    Given a vocabulary "A" with description "Version one" and changelog "Initial version."
    When I create a new version of vocabulary "A" with description "Version two" and changelog "Second version." and this content
      """
      @prefix ex: <{namespace:A}> .
      ex:s ex:p ex:o .
      broken [[[
      """
    Then the response status is "400"
    And the problem has one issue with in "body" and name "vocabularyFile"
    And vocabulary "A" has only versions "1"
    And version "1" of vocabulary "A" has status "ACTIVE"

  @AC_SIMPL-18183_AC2 @D9 @D10 @D65 @D140 @D181 @D48 @negative @BLG-err-problem @API-45
  Scenario: S1 rejects a literal for an object property with an N-Triples location
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with description "Invalid vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:A}> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "literal" .
      """
    Then the response status is "400"
    And the problem has one issue with in "body" and name "vocabularyFile"
    And the issue detail is "Literal value for object property"
    And the issue location is "statement '<{namespace:A}s> <{namespace:A}p> {dq}literal{dq}>'"
    And vocabulary "A" is absent from the list

  @D9 @D65 @D181 @D48 @negative @BLG-err-problem @API-45
  Scenario: S2 rejects a resource for a datatype property
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with description "Invalid vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:A}> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:DatatypeProperty .
      ex:s ex:p ex:o .
      """
    Then the response status is "400"
    And the problem has one issue with in "body" and name "vocabularyFile"
    And the issue detail is "Resource value for datatype property"
    And the issue location is "statement '<{namespace:A}s> <{namespace:A}p> <{namespace:A}o>'"

  @D9 @D65 @D199 @D48 @negative @BLG-err-problem @API-45
  Scenario: S2 writes a labelled blank node in its location
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with description "Invalid vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:A}> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:DatatypeProperty .
      ex:s ex:p _:blank .
      """
    Then the response status is "400"
    And the issue location is "statement '<{namespace:A}s> <{namespace:A}p> _:blank>'"

  @D9 @D65 @D199 @D48 @negative @BLG-err-problem @API-45
  Scenario: S2 writes an anonymous blank node as empty brackets
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with description "Invalid vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:A}> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:DatatypeProperty .
      ex:s ex:p [] .
      """
    Then the response status is "400"
    And the issue location is "statement '<{namespace:A}s> <{namespace:A}p> []>'"

  @D9 @D65 @D144 @D48 @negative @BLG-err-problem @API-45
  Scenario: S3 reports one issue for a property declared as both types
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with description "Invalid vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:A}> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:p a owl:ObjectProperty, owl:DatatypeProperty .
      """
    Then the response status is "400"
    And the problem has one issue with in "body" and name "vocabularyFile"
    And the issue detail is "Property declared as both object and datatype property"
    And the issue location is "resource '<{namespace:A}p>'"

  @AC_SIMPL-18183_AC2 @D9 @D53 @D65 @D142 @D48 @negative @BLG-err-problem @API-45
  Scenario: S4 compares language tags case-insensitively
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with description "Invalid vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:A}> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:s skos:prefLabel "First"@EN, "Second"@en .
      """
    Then the response status is "400"
    And the problem has one issue with in "body" and name "vocabularyFile"
    And the issue detail is "Duplicate preferred label for the same language"
    And the issue location is "resource '<{namespace:A}s>', language 'en'"
    And vocabulary "A" is absent from the list

  @D9 @D53 @D65 @D48 @negative @BLG-err-problem @API-45
  Scenario: S4 treats two untagged labels as one language
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with description "Invalid vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:A}> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:s skos:prefLabel "First", "Second" .
      """
    Then the response status is "400"
    And the issue location is "resource '<{namespace:A}s>', language 'none'"

  @D9 @D53
  Scenario: One untagged and one tagged preferred label do not violate S4
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with description "Valid vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:A}> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:s skos:prefLabel "First", "Second"@en .
      """
    Then the response status is "201"
    And the response field "validationWarnings" is an empty array

  @D9 @D65 @D143 @D48 @negative @BLG-err-problem @API-45
  Scenario: S5 reports one issue per resource for any number of disjoint pairs
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with description "Invalid vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:A}> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      ex:A a owl:Class .
      ex:B a owl:Class .
      ex:C a owl:Class .
      ex:A owl:disjointWith ex:B, ex:C .
      ex:B owl:disjointWith ex:C .
      ex:s a ex:A, ex:B, ex:C .
      """
    Then the response status is "400"
    And the problem has one issue with in "body" and name "vocabularyFile"
    And the issue detail is "Resource is an instance of disjoint classes"
    And the issue location is "resource '<{namespace:A}s>'"

  @D9 @D10 @D65 @D70 @D48 @negative @BLG-err-problem @API-45
  Scenario: A zero-byte file fails S6 at document level
    Given I am authenticated as "ga-admin"
    When I send multipart "POST" to "/vocabularies" as "ga-admin" with fields
      | field         | value             |
      | name          | {A}               |
      | description   | Empty vocabulary  |
      | changelog     | Initial version.  |
      | vocabularyFile | empty             |
    Then the response status is "400"
    And the problem has one issue with in "body" and name "vocabularyFile"
    And the issue detail is "Vocabulary contains no statements"
    And the issue location is "document"
    And vocabulary "A" is absent from the list

  @AC_SIMPL-18194_AC1 @D9 @D10 @D48 @negative @BLG-err-problem @API-45
  Scenario: Semantic validation returns all errors in one report
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with description "Invalid vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:A}> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      ex:p a owl:ObjectProperty .
      ex:s ex:p "literal" .
      ex:both a owl:ObjectProperty, owl:DatatypeProperty .
      ex:labels skos:prefLabel "First", "Second" .
      """
    Then the response status is "400"
    And the problem has "3" issues
    And the problem issue details include "Literal value for object property|Property declared as both object and datatype property|Duplicate preferred label for the same language"
    And vocabulary "A" is absent from the list

  @AC_SIMPL-18184_AC1 @D11 @D12
  Scenario: References to ACTIVE internal versions pass without a deprecation warning
    Given a vocabulary "Target" with description "Version one" and changelog "Initial version."
    When I create vocabulary "Source" with description "Referencing vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ref: <{contentBase}/content/{Target}/versions/1> .
      ex:s ex:p ex:o .
      """
    Then the response status is "201"
    And the response field "validationWarnings" is an empty array

  @AC_SIMPL-18184_AC2 @D3 @D11 @D47 @D10 @D65
  Scenario: A deprecated internal reference warns and creation continues as decided
    Given a vocabulary "Target" with description "Version one" and changelog "Initial version."
    And vocabulary "Target" has a new version with description "Version two" and changelog "Second version."
    When I create vocabulary "Source" with description "Referencing vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ref: <{contentBase}/content/{Target}/versions/1#> .
      ex:s ex:p ex:o .
      """
    Then the response status is "201"
    And the response has "1" validation warnings
    And the response has a validation warning with code "deprecatedVocabularyReference", description "Referenced internal vocabulary '{Target}' version 1 is deprecated. Use version 2, the latest ACTIVE version." and location "prefix 'ref' -> '{contentBase}/content/{Target}/versions/1#'"
    And the validation warnings are not present in the stored version for vocabulary "Source" version "1"

  @AC_SIMPL-18184_AC2 @D3 @D11 @D47 @D10 @D65
  Scenario: A deprecated internal reference warns on a new version and creation continues
    Given a vocabulary "Target" with description "Version one" and changelog "Initial version."
    And vocabulary "Target" has a new version with description "Version two" and changelog "Second version."
    And a vocabulary "Source" with description "Version one" and changelog "Initial version."
    When I create a new version of vocabulary "Source" with description "Version two" and changelog "Reference change." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ref: <{contentBase}/content/{Target}/versions/1#> .
      ex:s ex:p ex:o .
      """
    Then the response status is "201"
    And the response has "1" validation warnings
    And the response has a validation warning with code "deprecatedVocabularyReference", description "Referenced internal vocabulary '{Target}' version 1 is deprecated. Use version 2, the latest ACTIVE version." and location "prefix 'ref' -> '{contentBase}/content/{Target}/versions/1#'"
    And the validation warnings are not present in the stored version for vocabulary "Source" version "2"
    And version "1" of vocabulary "Source" has status "DEPRECATED"
    And version "2" of vocabulary "Source" has status "ACTIVE"

  @D3 @D11 @D47
  Scenario: A reference to a DEPRECATED vocabulary recommends no version
    Given a vocabulary "Target" with description "Version one" and changelog "Initial version."
    And vocabulary "Target" has status "DEPRECATED"
    When I create vocabulary "Source" with description "Referencing vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ref: <{contentBase}/content/{Target}/versions/1> .
      ex:s ex:p ex:o .
      """
    Then the response status is "201"
    And the response has a validation warning with code "deprecatedVocabularyReference", description "Referenced internal vocabulary '{Target}' version 1 is deprecated. The vocabulary '{Target}' is deprecated." and location "prefix 'ref' -> '{contentBase}/content/{Target}/versions/1'"

  @AC_SIMPL-18184_AC3 @D8 @D12 @D47 @D65 @D48 @negative @BLG-err-problem @API-45
  Scenario: A missing internal version is an S7 error and nothing is stored
    Given a vocabulary "Target" with description "Version one" and changelog "Initial version."
    When I create vocabulary "Source" with description "Referencing vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ref: <{contentBase}/content/{Target}/versions/99> .
      ex:s ex:p ex:o .
      """
    Then the response status is "400"
    And the problem has one issue with in "body" and name "vocabularyFile"
    And the issue detail is "Referenced internal vocabulary '{Target}' version 99 does not exist."
    And the issue location is "prefix 'ref' -> '{contentBase}/content/{Target}/versions/99'"
    And vocabulary "Source" is absent from the list
    And vocabulary "Target" has only versions "1"

  @D12 @D47 @D48 @negative @BLG-err-problem @API-45
  Scenario: A missing internal name without a version uses the name-only S7 text
    Given I am authenticated as "ga-admin"
    When I create vocabulary "Source" with description "Referencing vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ref: <{contentBase}/content/{Missing}> .
      ex:s ex:p ex:o .
      """
    Then the response status is "400"
    And the issue detail is "Referenced internal vocabulary '{Missing}' does not exist."

  @D12 @D69 @D48 @negative @BLG-err-problem @API-45
  Scenario: A non-numeric internal version segment is an S7 error
    Given a vocabulary "Target" with description "Version one" and changelog "Initial version."
    When I create vocabulary "Source" with description "Referencing vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ref: <{contentBase}/content/{Target}/versions/abc> .
      ex:s ex:p ex:o .
      """
    Then the response status is "400"
    And the issue detail is "Referenced internal vocabulary '{Target}' version abc does not exist."

  @D69 @D192 @D48 @negative @BLG-err-problem @API-45
  Scenario: An empty internal version segment is an S7 error
    Given a vocabulary "Target" with description "Version one" and changelog "Initial version."
    When I create vocabulary "Source" with description "Referencing vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ref: <{contentBase}/content/{Target}/versions/> .
      ex:s ex:p ex:o .
      """
    Then the response status is "400"
    And the issue detail is "Referenced internal vocabulary '{Target}' version  does not exist."

  @D12 @D146
  Scenario: Any further path under an existing internal name resolves to its latest version
    Given a vocabulary "Target" with description "Version one" and changelog "Initial version."
    When I create vocabulary "Source" with description "Referencing vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ref: <{contentBase}/content/{Target}/anything/else> .
      ex:s ex:p ex:o .
      """
    Then the response status is "201"
    And the response field "validationWarnings" is an empty array

  @D12 @D69
  Scenario: An invalid internal name shape is external and only warns
    Given I am authenticated as "ga-admin"
    When I create vocabulary "Source" with description "Referencing vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ref: <{contentBase}/content/lower/versions/1> .
      ex:s ex:p ex:o .
      """
    Then the response status is "201"
    And the response has a validation warning with code "externalReferenceSkipped" and location "prefix 'ref' -> '{contentBase}/content/lower/versions/1'"

  @D10 @D12 @D65
  Scenario: An unregistered external namespace warns without blocking and is not stored
    Given I am authenticated as "ga-admin"
    When I create vocabulary "Source" with description "Referencing vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ext: <https://example.com/{run}/unknown#> .
      ex:s ex:p ex:o .
      """
    Then the response status is "201"
    And the response has "1" validation warnings
    And the response has a validation warning with code "externalReferenceSkipped" and location "prefix 'ext' -> 'https://example.com/{run}/unknown#'"
    And every validation warning code is in "externalReferenceSkipped|deprecatedVocabularyReference|semanticReasoningSkipped"
    And the validation warnings are not present in the stored version for vocabulary "Source" version "1"

  @D12 @D145
  Scenario: A namespace declared under two prefixes is checked once at its first location
    Given I am authenticated as "ga-admin"
    When I create vocabulary "Source" with description "Referencing vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix first: <https://example.com/{run}/unknown#> .
      @prefix second: <https://example.com/{run}/unknown#> .
      ex:s ex:p ex:o .
      """
    Then the response status is "201"
    And the response has "1" validation warnings
    And the response has a validation warning with code "externalReferenceSkipped" and location "prefix 'first' -> 'https://example.com/{run}/unknown#'"

  @D12 @D198
  Scenario: W3C namespaces are recognised by IRI rather than prefix name
    Given I am authenticated as "ga-admin"
    When I create vocabulary "Source" with description "Referencing vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix arbitrary: <http://www.w3.org/2004/02/skos/core#> .
      ex:s a arbitrary:Concept ;
        arbitrary:prefLabel "Concept"@en .
      """
    Then the response status is "201"
    And the response field "validationWarnings" is an empty array

  @D12 @D42
  Scenario: A registered external alias suppresses the external reference warning
    Given an external vocabulary "E" with namespace "https://example.com/{run}/registered#" and aliases "https://example.com/{run}/alias#"
    When I create vocabulary "Source" with description "Referencing vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix ext: <https://example.com/{run}/alias#> .
      ex:s ex:p ex:o .
      """
    Then the response status is "201"
    And the response field "validationWarnings" is an empty array

  @D12 @D171
  Scenario: References to the vocabulary being created are ignored
    Given I am authenticated as "ga-admin"
    When I create vocabulary "Source" with description "Referencing vocabulary" and changelog "Initial version." and this content
      """
      @prefix ex: <{namespace:Source}> .
      @prefix self: <{contentBase}/content/{Source}/versions/99> .
      ex:s ex:p ex:o .
      """
    Then the response status is "201"
    And the response field "validationWarnings" is an empty array

  @D57 @D171 @D181 @D48 @negative @BLG-err-problem @API-45
  Scenario: Relative IRIs resolve against the new version content URL for validation
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with description "Invalid vocabulary" and changelog "Initial version." and this content
      """
      @prefix : <#> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      :p a owl:ObjectProperty .
      :s :p "literal" .
      """
    Then the response status is "400"
    And the issue location is "statement '<{contentBase}/content/{A}/versions/1#s> <{contentBase}/content/{A}/versions/1#p> {dq}literal{dq}>'"

  @D29 @D57 @D70 @D171
  Scenario: Relative content is stored and downloaded byte for byte
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with description "Relative vocabulary" and changelog "Initial version." and this content
      """
      @prefix : <#> .
      :s :p :o .
      """
    Then the response status is "201"
    And the response field "validationWarnings" is an empty array
    When I send "GET" to "/content/{A}/versions/1" as "ga-viewer"
    Then the response status is "200"
    And the download is the content of version "1" of vocabulary "A"

  @D9 @D12 @D29 @D57 @D171 @D48 @negative @BLG-err-problem @API-45
  Scenario: Relative IRIs and self references are resolved for versions two and three
    Given a vocabulary "Source" with description "Version one" and changelog "Initial version."
    When I create a new version of vocabulary "Source" with description "Version two" and changelog "Second version." and this content
      """
      @prefix : <#> .
      @prefix self: <{contentBase}/content/{Source}/versions/99> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      :p a owl:ObjectProperty .
      :s :p "literal" .
      """
    Then the response status is "400"
    And the problem has one issue with in "body" and name "vocabularyFile"
    And the issue location is "statement '<{contentBase}/content/{Source}/versions/2#s> <{contentBase}/content/{Source}/versions/2#p> {dq}literal{dq}>'"
    And vocabulary "Source" has only versions "1"
    When I create a new version of vocabulary "Source" with description "Version two" and changelog "Second version." and this content
      """
      @prefix : <#> .
      @prefix self: <{contentBase}/content/{Source}/versions/99> .
      :s :p :o .
      """
    Then the response status is "201"
    And the response field "validationWarnings" is an empty array
    When I send "GET" to "/content/{Source}/versions/2" as "ga-viewer"
    Then the response status is "200"
    And the download is the content of version "2" of vocabulary "Source"
    When I create a new version of vocabulary "Source" with description "Version three" and changelog "Third version." and this content
      """
      @prefix : <#> .
      @prefix self: <{contentBase}/content/{Source}/versions/99> .
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      :p a owl:ObjectProperty .
      :s :p "literal" .
      """
    Then the response status is "400"
    And the problem has one issue with in "body" and name "vocabularyFile"
    And the issue location is "statement '<{contentBase}/content/{Source}/versions/3#s> <{contentBase}/content/{Source}/versions/3#p> {dq}literal{dq}>'"
    And vocabulary "Source" has only versions "1|2"
    And version "2" of vocabulary "Source" has status "ACTIVE"

  @Q2 @NFR-04 @D9 @D125 @D48 @negative @BLG-err-problem @API-45
  Scenario: A validation report holds exactly 1000 issues
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with "1000" duplicate label errors
    Then the response status is "400"
    And the problem has "1000" issues
    And the problem has an issue with in "body", name "vocabularyFile" and location "resource '<{namespace:A}s0>', language 'none'"

  @Q2 @NFR-04 @D9 @D125 @D48 @negative @BLG-err-problem @API-45
  Scenario: A validation report above 1000 issues is truncated in file order
    Given I am authenticated as "ga-admin"
    When I create vocabulary "A" with "1001" duplicate label errors
    Then the response status is "400"
    And the problem has "1000" issues
    And the response field "truncated" is the boolean "true"
    And the problem has an issue with in "body", name "vocabularyFile" and location "resource '<{namespace:A}s0>', language 'none'"
    And the problem has an issue with in "body", name "vocabularyFile" and location "resource '<{namespace:A}s999>', language 'none'"
    And the problem has no issue with location "resource '<{namespace:A}s1000>', language 'none'"
    And the duplicate-label issues for vocabulary "A" run from "s0" through "s999" in file order
