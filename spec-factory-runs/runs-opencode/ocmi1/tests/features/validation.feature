Feature: Syntax and semantic validation

  @AC_SIMPL-18183_AC2 @AC_SIMPL-18194_AC1 @D9 @D10 @D65 @D181 @BLG-err-problem @negative
  Scenario: S1 reports a literal for an object property with an N-Triples location
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:S1Literal | |
      | description | S1 case | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:s1.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And every validation issue has in "body", name "vocabularyFile" and type "urn:problem-type:belgif:input-validation:invalidInput"
    And the validation report has an issue with detail "Literal value for object property" and location "statement '<https://example.org/s1#subject> <https://example.org/s1#prop> \"literal\"'"
    And no vocabulary was stored with the scenario prefix

  @AC_SIMPL-18183_AC2 @AC_SIMPL-18194_AC1 @D9 @D10 @D65 @D140 @D181 @negative
  Scenario: S1 location writes a language tagged literal in N-Triples form
    When I create vocabulary "S1LanguageLiteral" with description "S1 language case" and changelog "Initial version." and this Turtle file
      """
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      @prefix ex: <https://example.org/s1lang#> .
      ex:prop a owl:ObjectProperty .
      ex:subject ex:prop "hello"@en .
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has an issue with detail "Literal value for object property" and location "statement '<https://example.org/s1lang#subject> <https://example.org/s1lang#prop> \"hello\"@en'"
    And no vocabulary was stored with the scenario prefix
    And no vocabulary was stored with the scenario prefix

  @AC_SIMPL-18183_AC2 @AC_SIMPL-18194_AC1 @D9 @D10 @D65 @D181 @negative
  Scenario: S2 reports a resource for a datatype property with an N-Triples location
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:S2Resource | |
      | description | S2 case | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:s2.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has an issue with detail "Resource value for datatype property" and location "statement '<https://example.org/s2#subject> <https://example.org/s2#prop> <https://example.org/s2#object>'"
    And no vocabulary was stored with the scenario prefix
    And no vocabulary was stored with the scenario prefix

  @D9 @D10 @D65 @D181 @D199 @negative
  Scenario: S2 reports blank node objects with the decided N-Triples locations
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:S2BlankNode | |
      | description | S2 blank node case | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:s2-blank.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has 2 issues
    And the validation report has an issue with detail "Resource value for datatype property" and location "statement '<https://example.org/s2b#subject> <https://example.org/s2b#prop> _:b1'"
    And the validation report has an issue with detail "Resource value for datatype property" and location "statement '<https://example.org/s2b#other> <https://example.org/s2b#prop> []'"
    And no vocabulary was stored with the scenario prefix

  @AC_SIMPL-18183_AC2 @AC_SIMPL-18194_AC1 @D9 @D10 @D65 @D144 @negative
  Scenario: S3 reports one issue per property declared as both object and datatype property
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:S3Property | |
      | description | S3 case | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:s3.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has 1 issues
    And the validation report has an issue with detail "Property declared as both object and datatype property" and location "resource '<https://example.org/s3#prop>'"
    When I create vocabulary "S3TwoProperties" with description "S3 two properties" and changelog "Initial version." and this Turtle file
      """
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      @prefix ex: <https://example.org/s3two#> .
      ex:p1 a owl:ObjectProperty, owl:DatatypeProperty .
      ex:p2 a owl:ObjectProperty, owl:DatatypeProperty .
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has 2 issues
    And the validation report has an issue with detail "Property declared as both object and datatype property" and location "resource '<https://example.org/s3two#p1>'"
    And the validation report has an issue with detail "Property declared as both object and datatype property" and location "resource '<https://example.org/s3two#p2>'"
    And no vocabulary was stored with the scenario prefix

  @AC_SIMPL-18183_AC2 @AC_SIMPL-18194_AC1 @D9 @D10 @D65 @D142 @negative
  Scenario: S4 compares language tags case-insensitively and writes the tag lower case
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:S4CaseTag | |
      | description | S4 case | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:s4-case.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has 1 issues
    And the validation report has an issue with detail "Duplicate preferred label for the same language" and location "resource '<https://example.org/s4#subject>', language 'en'"
    And no vocabulary was stored with the scenario prefix

  @AC_SIMPL-18183_AC2 @D9 @D10 @D65 @D53 @negative
  Scenario: S4 treats untagged preferred labels as one language
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:S4Untagged | |
      | description | S4 untagged | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:s4-untagged.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has an issue with detail "Duplicate preferred label for the same language" and location "resource '<https://example.org/s4u#subject>', language 'none'"
    And no vocabulary was stored with the scenario prefix

  @AC_SIMPL-18183_AC1 @D53 @D9
  Scenario: S4 allows one untagged and one tagged preferred label
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:S4Mixed | |
      | description | S4 mixed | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:s4-mixed.ttl | vocab.ttl |
    Then the response status is 201
    And the response validation warnings are empty

  @AC_SIMPL-18183_AC2 @D9 @D10 @D65 @D143 @negative
  Scenario: S5 reports one issue per resource whatever the number of disjoint pairs
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:S5Disjoint | |
      | description | S5 case | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:s5.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has 1 issues
    And the validation report has an issue with detail "Resource is an instance of disjoint classes" and location "resource '<https://example.org/s5#subject>'"
    And no vocabulary was stored with the scenario prefix

  @AC_SIMPL-18183_AC2 @AC_SIMPL-18194_AC1 @D9 @D10 @D65 @D47 @D69 @negative
  Scenario: S7 reports a missing internal version, missing name and non-numeric version
    Given a vocabulary named "S7Target" exists
    And a vocabulary named "S7Consumer" exists
    And the current state of vocabulary "S7Consumer" is remembered as "s7Before"
    When I create a new version of "S7Consumer" with description "S7 version" and changelog "Use missing version" and this Turtle file
      """
      @prefix ex: <https://example.org/s7a#> .
      @prefix miss: <{contentBase}/content/{name:S7Target}/versions/9#> .
      ex:subject a ex:Type .
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has an issue with detail "Referenced internal vocabulary '{name:S7Target}' version 9 does not exist." and location "prefix 'miss' -> '{contentBase}/content/{name:S7Target}/versions/9#'"
    When I create a new version of "S7Consumer" with description "S7 name" and changelog "Use missing name" and this Turtle file
      """
      @prefix ex: <https://example.org/s7b#> .
      @prefix miss: <{contentBase}/content/UnknownS7Name#> .
      ex:subject a ex:Type .
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has an issue with detail "Referenced internal vocabulary 'UnknownS7Name' does not exist." and location "prefix 'miss' -> '{contentBase}/content/UnknownS7Name#'"
    When I create a new version of "S7Consumer" with description "S7 non numeric" and changelog "Use malformed version" and this Turtle file
      """
      @prefix ex: <https://example.org/s7c#> .
      @prefix miss: <{contentBase}/content/{name:S7Target}/versions/abc#> .
      ex:subject a ex:Type .
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has an issue with detail "Referenced internal vocabulary '{name:S7Target}' version abc does not exist." and location "prefix 'miss' -> '{contentBase}/content/{name:S7Target}/versions/abc#'"
    And the vocabulary "S7Consumer" matches the remembered state "s7Before"

  @D9 @D47 @D192 @negative
  Scenario: S7 reports an empty version segment
    Given a vocabulary named "S7EmptyTarget" exists
    When I create vocabulary "S7EmptyVersion" with description "S7 empty version" and changelog "Initial version." and this Turtle file
      """
      @prefix ex: <https://example.org/s7d#> .
      @prefix miss: <{contentBase}/content/{name:S7EmptyTarget}/versions/> .
      ex:subject a ex:Type .
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has an issue with detail "Referenced internal vocabulary '{name:S7EmptyTarget}' version  does not exist." and location "prefix 'miss' -> '{contentBase}/content/{name:S7EmptyTarget}/versions/'"
    And no vocabulary named "S7EmptyVersion" was stored

  @AC_SIMPL-18183_AC1 @D12 @D47 @D146
  Scenario: Other paths under an internal name resolve to the latest version
    Given a vocabulary named "NestedTarget" exists
    And a vocabulary named "NestedConsumer" exists
    When I create a new version of "NestedConsumer" with description "Nested reference" and changelog "Use nested path" and this Turtle file
      """
      @prefix ex: <https://example.org/nested#> .
      @prefix ref: <{contentBase}/content/{name:NestedTarget}/anything/else#> .
      ex:subject a ex:Type .
      """
    Then the response status is 201
    And the response validation warnings are empty
    When I create a new version of "NestedConsumer" with description "Nested missing" and changelog "Use missing nested path" and this Turtle file
      """
      @prefix ex: <https://example.org/nested#> .
      @prefix ref: <{contentBase}/content/UnknownNestedName/anything/else#> .
      ex:subject a ex:Type .
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has an issue with detail "Referenced internal vocabulary 'UnknownNestedName' does not exist." and location "prefix 'ref' -> '{contentBase}/content/UnknownNestedName/anything/else#'"

  @D57 @D171 @D11 @D47
  Scenario: A relative namespace is resolved against the content URL and its location is written as declared
    Given a vocabulary named "RelativeTarget" exists with 2 versions
    And a vocabulary named "RelativeConsumer" exists
    When I create a new version of "RelativeConsumer" with description "Relative reference" and changelog "Use relative namespace" and this Turtle file
      """
      @prefix ex: <https://example.org/relative#> .
      @prefix dep: <../../{name:RelativeTarget}/versions/1#> .
      ex:subject a ex:Type .
      """
    Then the response status is 201
    And the response has 1 validation warnings
    And the response has a validation warning with code "deprecatedVocabularyReference" and location "prefix 'dep' -> '../../{name:RelativeTarget}/versions/1#'"
    And the response has a validation warning with code "deprecatedVocabularyReference" whose description contains "Referenced internal vocabulary '{name:RelativeTarget}' version 1 is deprecated."

  @D12 @D65 @D198
  Scenario: W3C namespaces are recognised by IRI and not by prefix name
    When I create vocabulary "W3cByIri" with description "W3C IRI case" and changelog "Initial version." and this Turtle file
      """
      @prefix foo: <http://www.w3.org/2004/02/skos/core#> .
      @prefix skos: <https://not-w3c.example/ns/> .
      @prefix ex: <https://example.org/w3c#> .
      ex:subject a foo:Concept .
      """
    Then the response status is 201
    And the response has 1 validation warnings
    And the response has a validation warning with code "externalReferenceSkipped" and location "prefix 'skos' -> 'https://not-w3c.example/ns/'"

  @D12 @D65 @D145
  Scenario: A namespace declared twice is checked once at its first declaration
    When I create vocabulary "DuplicatePrefix" with description "Duplicate prefix case" and changelog "Initial version." and this Turtle file
      """
      @prefix first: <https://external.example/same/> .
      @prefix second: <https://external.example/same/> .
      @prefix ex: <https://example.org/dup#> .
      ex:subject a ex:Type .
      """
    Then the response status is 201
    And the response has 1 validation warnings
    And the response has a validation warning with code "externalReferenceSkipped" and location "prefix 'first' -> 'https://external.example/same/'"

  @D12 @D65 @D69
  Scenario: A content prefix without a valid vocabulary name is external
    When I create vocabulary "BadContentPrefix" with description "Bad content prefix" and changelog "Initial version." and this Turtle file
      """
      @prefix noname: <{contentBase}/content/> .
      @prefix badname: <{contentBase}/content/bad-name#> .
      @prefix ex: <https://example.org/badprefix#> .
      ex:subject a ex:Type .
      """
    Then the response status is 201
    And the response has 2 validation warnings
    And the response has a validation warning with code "externalReferenceSkipped" and location "prefix 'noname' -> '{contentBase}/content/'"
    And the response has a validation warning with code "externalReferenceSkipped" and location "prefix 'badname' -> '{contentBase}/content/bad-name#'"

  @AC_SIMPL-18194_AC1 @AC_SIMPL-18183_AC2 @D9 @D10 @D65 @negative
  Scenario: All semantic errors are returned in a single response
    When I send a multipart POST to "/vocabularies" with parts
      | field | value | filename |
      | name | @mapped:MultipleErrors | |
      | description | Multiple errors | |
      | changelog | Initial version. | |
      | vocabularyFile | @fixture:multiple-errors.ttl | vocab.ttl |
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has 2 issues
    And the validation report has an issue with detail "Literal value for object property" and location "statement '<https://example.org/multi#subj> <https://example.org/multi#prop> \"bad literal\"'"
    And the validation report has an issue with detail "Duplicate preferred label for the same language" and location "resource '<https://example.org/multi#skosSubject>', language 'en'"
    And no vocabulary was stored with the scenario prefix

  @AC_SIMPL-18181_AC2 @D9 @D10 @negative
  Scenario: A syntax error stops semantic validation
    When I create vocabulary "SyntaxStopsSemantic" with description "Syntax first" and changelog "Initial version." and this Turtle file
      """
      @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
      @prefix ex: <https://example.org/syntaxfirst#> .
      ex:bad a ex:T @ .
      ex:subject skos:prefLabel "One"@en, "Two"@en .
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has a syntax issue
    And the validation report has 1 issues

  @D125 @D9 @D10 @D65 @negative
  Scenario: A validation report with more than 1000 issues is truncated to 1000
    When I create a vocabulary with 1001 semantic errors
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And every validation issue has in "body", name "vocabularyFile" and type "urn:problem-type:belgif:input-validation:invalidInput"
    And the validation report has 1000 issues
    And the validation report is truncated
    And the response JSON field "issues.0.location" contains "s0000"
    And the response JSON field "issues.0.detail" equals "Duplicate preferred label for the same language"
    And the response JSON field "issues.999.location" contains "s0999"

  @D9 @D10 @D65 @D140 @D181 @D199 @negative
  Scenario: Blank nodes in S1 locations use the decided forms
    When I create vocabulary "BlankNodeLocation" with description "Blank node case" and changelog "Initial version." and this Turtle file
      """
      @prefix owl: <http://www.w3.org/2002/07/owl#> .
      @prefix ex: <https://example.org/bnode#> .
      ex:prop a owl:ObjectProperty .
      _:b1 ex:prop "literal" .
      [ a ex:Thing ] ex:prop "anonymous" .
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the validation report has an issue with detail "Literal value for object property" and location "statement '_:b1 <https://example.org/bnode#prop> \"literal\"'"
    And the validation report has an issue with detail "Literal value for object property" and location "statement '[] <https://example.org/bnode#prop> \"anonymous\"'"


  @D5 @D11 @D12 @D47 @D171
  Scenario: Create resolves aliases, ignores the vocabulary itself and uses the highest version for name-only references
    Given an external vocabulary named "RefAliasSuppress" exists with namespaceUri "https://example.org/{run}/ref-alias-ns" and aliasUris "https://example.org/{run}/ref-alias-alias"
    And a vocabulary named "RefHighestCreate" exists with 2 versions
    And version 1 of vocabulary "RefHighestCreate" has status "ACTIVE"
    And version 2 of vocabulary "RefHighestCreate" has status "DEPRECATED"
    When I create vocabulary "RefAliasCreateConsumer" with description "Alias suppression" and changelog "Alias reference" and this Turtle file
      """
      @prefix ex: <https://example.org/refaliascreate#> .
      @prefix alias: <https://example.org/{run}/ref-alias-alias/> .
      ex:subject a ex:Type .
      """
    Then the response status is 201
    And the response validation warnings are empty
    When I create vocabulary "RefSelfCreate" with description "Self reference" and changelog "Own namespace" and this Turtle file
      """
      @prefix ex: <https://example.org/refselfcreate#> .
      @prefix self: <{contentBase}/content/{name:RefSelfCreate}/versions/1#> .
      ex:subject a ex:Type .
      """
    Then the response status is 201
    And the response validation warnings are empty
    When I create vocabulary "RefNameOnlyCreate" with description "Name-only highest" and changelog "Name-only reference" and this Turtle file
      """
      @prefix ex: <https://example.org/refnameonlycreate#> .
      @prefix ref: <{contentBase}/content/{name:RefHighestCreate}#> .
      ex:subject a ex:Type .
      """
    Then the response status is 201
    And the response has 1 validation warnings
    And the response has a validation warning with code "deprecatedVocabularyReference" and description "Referenced internal vocabulary '{name:RefHighestCreate}' version 2 is deprecated. Use version 1, the latest ACTIVE version."
    And the response has a validation warning with code "deprecatedVocabularyReference" and location "prefix 'ref' -> '{contentBase}/content/{name:RefHighestCreate}#'"

  @D5 @D11 @D12 @D47 @D171
  Scenario: New version resolves aliases, ignores the vocabulary itself and uses the highest version for name-only references
    Given an external vocabulary named "RefAliasSuppressV" exists with namespaceUri "https://example.org/{run}/ref-alias-v-ns" and aliasUris "https://example.org/{run}/ref-alias-v-alias"
    And a vocabulary named "RefHighestVersion" exists with 2 versions
    And version 1 of vocabulary "RefHighestVersion" has status "ACTIVE"
    And version 2 of vocabulary "RefHighestVersion" has status "DEPRECATED"
    And a vocabulary named "RefAliasVersionConsumer" exists
    And a vocabulary named "RefSelfVersionConsumer" exists
    And a vocabulary named "RefNameOnlyVersionConsumer" exists
    When I create a new version of "RefAliasVersionConsumer" with description "Alias suppression" and changelog "Alias reference" and this Turtle file
      """
      @prefix ex: <https://example.org/refaliasversion#> .
      @prefix alias: <https://example.org/{run}/ref-alias-v-alias/> .
      ex:subject a ex:Type .
      """
    Then the response status is 201
    And the response validation warnings are empty
    When I create a new version of "RefSelfVersionConsumer" with description "Self reference" and changelog "Own namespace" and this Turtle file
      """
      @prefix ex: <https://example.org/refselfversion#> .
      @prefix self: <{contentBase}/content/{name:RefSelfVersionConsumer}/versions/2#> .
      ex:subject a ex:Type .
      """
    Then the response status is 201
    And the response validation warnings are empty
    When I create a new version of "RefNameOnlyVersionConsumer" with description "Name-only highest" and changelog "Name-only reference" and this Turtle file
      """
      @prefix ex: <https://example.org/refnameonlyversion#> .
      @prefix ref: <{contentBase}/content/{name:RefHighestVersion}#> .
      ex:subject a ex:Type .
      """
    Then the response status is 201
    And the response has 1 validation warnings
    And the response has a validation warning with code "deprecatedVocabularyReference" and description "Referenced internal vocabulary '{name:RefHighestVersion}' version 2 is deprecated. Use version 1, the latest ACTIVE version."
    And the response has a validation warning with code "deprecatedVocabularyReference" and location "prefix 'ref' -> '{contentBase}/content/{name:RefHighestVersion}#'"
