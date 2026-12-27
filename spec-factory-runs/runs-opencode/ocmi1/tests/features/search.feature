Feature: Vocabulary search operations

  @D38 @D153 @D184 @D26 @D25
  Scenario: Internal search returns latest and version references in request order without paging links
    Given a vocabulary named "SearchTarget" exists with 2 versions
    When I search internal vocabularies with JSON
      """
      {"items": [{"name": "{name:SearchTarget}"}, {"name": "{name:SearchTarget}", "version": 1}, {"name": "{name:SearchTarget}", "version": 99}, {"name": "MissingSearchTarget"}]}
      """
    Then the response status is 200
    And the response has paging page 1, pageSize 100, total 2, totalPages 1
    And the response has no paging links
    And the response JSON field "items.0.name" equals "@mapped:SearchTarget"
    And the response JSON field "items.0.version" equals "2"
    And the response JSON field "items.0.status" equals "ACTIVE"
    And the response JSON field "items.0.latest" equals "true"
    And the response JSON field "items.0.href" equals "/vocabularies/@mapped:SearchTarget/versions/2"
    And the response JSON field "items.0.contentHref" equals "{contentBase}/content/@mapped:SearchTarget"
    And the response JSON field "items.1.name" equals "@mapped:SearchTarget"
    And the response JSON field "items.1.version" equals "1"
    And the response JSON field "items.1.status" equals "DEPRECATED"
    And the response JSON field "items.1.latest" equals "false"
    And the response JSON field "items.1.href" equals "/vocabularies/@mapped:SearchTarget/versions/1"
    And the response JSON field "items.1.contentHref" equals "{contentBase}/content/@mapped:SearchTarget/versions/1"

  @D38 @D153
  Scenario: Internal search removes repeated references and keeps latest and explicit version separate
    Given a vocabulary named "SearchDedup" exists with 2 versions
    When I search internal vocabularies with JSON
      """
      {"items": [{"name": "{name:SearchDedup}"}, {"name": "{name:SearchDedup}"}, {"name": "{name:SearchDedup}", "version": 2}, {"name": "{name:SearchDedup}", "version": 2}]}
      """
    Then the response status is 200
    And the response has paging page 1, pageSize 100, total 2, totalPages 1
    And the response has no paging links
    And the response JSON field "items.0.latest" equals "true"
    And the response JSON field "items.0.version" equals "2"
    And the response JSON field "items.1.latest" equals "false"
    And the response JSON field "items.1.version" equals "2"

  @D38 @D3 @D25
  Scenario: Internal search reports vocabulary status for latest and version status for an explicit version
    Given a vocabulary named "SearchDepVocab" exists with 2 versions
    And vocabulary "SearchDepVocab" has status "DEPRECATED"
    When I search internal vocabularies with JSON
      """
      {"items": [{"name": "{name:SearchDepVocab}"}, {"name": "{name:SearchDepVocab}", "version": 2}]}
      """
    Then the response status is 200
    And the response JSON field "items.0.latest" equals "true"
    And the response JSON field "items.0.status" equals "DEPRECATED"
    And the response JSON field "items.1.latest" equals "false"
    And the response JSON field "items.1.status" equals "ACTIVE"

  @D54 @D38
  Scenario: Internal search matches the vocabulary name exactly
    Given a vocabulary named "SearchCase" exists
    When I search internal vocabularies with JSON
      """
      {"items": [{"name": "{name:SearchCase}"}]}
      """
    Then the response status is 200
    And the response JSON field "total" equals "1"
    When I search internal vocabularies with JSON
      """
      {"items": [{"name": "{run}searchcase"}]}
      """
    Then the response status is 200
    And the response JSON field "total" equals "0"
    And the response JSON field "totalPages" equals "0"
    And the response JSON array "items" has 0 items
    And the response has no paging links

  @D38 @D68 @D182 @D205 @D52 @Q2 @negative
  Scenario: Internal search validates items and array limits
    Given a vocabulary named "SearchLimit" exists
    When I search internal vocabularies with JSON
      """
      {"items": []}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "items"
    When I search internal vocabularies with JSON
      """
      {}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "items"
    When I search internal vocabularies with JSON
      """
      {"items": [{"name": "bad-name"}]}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "items[0].name"
    When I search internal vocabularies with JSON
      """
      {"items": [{"name": "{name:SearchLimit}", "version": 0}]}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "items[0].version"
    When I search internal vocabularies with JSON
      """
      {"items": [{"name": "{name:SearchLimit}", "version": 1.5}]}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "items[0].version"
    When I search internal vocabularies with JSON
      """
      {"items": [{"name": "{name:SearchLimit}"}], "extra": true}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "extra"
    When I search internal vocabularies with 101 references to "SearchLimit"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "items"
    When I search internal vocabularies with 100 references to "SearchLimit"
    Then the response status is 200
    And the response JSON field "total" equals "1"

  @D38 @D21 @D52 @D15 @D63 @D162 @D150 @negative
  Scenario: Internal search rejects query parameters, wrong media types and oversized JSON bodies
    When I send a POST request to "/vocabularies/searches?page=1" with JSON
      """
      {"items": [{"name": "SomeValidName"}]}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "page"
    When I send a POST request to "/vocabularies/searches?extra=1" with JSON
      """
      {"items": [{"name": "SomeValidName"}]}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "extra"
    When I send a POST request to "/vocabularies/searches" with content type "text/plain" and body
      """
      {"items": [{"name": "SomeValidName"}]}
      """
    Then the response is a problem with status 415 and type "urn:problem-type:simpl:unsupportedMediaType"
    When I send a POST request to "/vocabularies/searches" with content type "application/json", Accept "text/html" and body
      """
      {"items": [{"name": "SomeValidName"}]}
      """
    Then the response is a problem with status 406 and type "urn:problem-type:simpl:notAcceptable"
    When I send a JSON body of 1048576 bytes to "/vocabularies/searches"
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "items"
    When I send a JSON body of 1048577 bytes to "/vocabularies/searches"
    Then the response is a problem with status 413 and type "urn:problem-type:simpl:payloadTooLarge"
    And the problem detail is "The request body is larger than 1 MB."
    And the response has no issues

  @D38 @D153 @D41 @D30
  Scenario: External search matches namespace and alias URIs in the decided order
    Given an external vocabulary named "ExtSearchA" exists with namespaceUri "https://example.org/{run}/search-a" and aliasUris "https://example.org/{run}/search-a-alias"
    And an external vocabulary named "ExtSearchB" exists with namespaceUri "https://example.org/{run}/search-b" and aliasUris "https://example.org/{run}/search-b-alias"
    When I search external vocabularies with JSON
      """
      {"namespaceUri": "https://example.org/{run}/search-a/"}
      """
    Then the response status is 200
    And the response has paging page 1, pageSize 100, total 1, totalPages 1
    And the response has no paging links
    And the response JSON field "items.0.name" equals "@mapped:ExtSearchA"
    When I search external vocabularies with JSON
      """
      {"aliasUri": "https://example.org/{run}/search-a-alias/"}
      """
    Then the response status is 200
    And the response has paging page 1, pageSize 100, total 1, totalPages 1
    And the response JSON field "items.0.name" equals "@mapped:ExtSearchA"
    When I search external vocabularies with JSON
      """
      {"namespaceUris": ["https://example.org/{run}/search-b", "https://example.org/{run}/search-a"], "aliasUris": ["https://example.org/{run}/search-a-alias", "https://example.org/{run}/search-b-alias"]}
      """
    Then the response status is 200
    And the response has paging page 1, pageSize 100, total 2, totalPages 1
    And the response has no paging links
    And the response JSON field "items.0.name" equals "@mapped:ExtSearchB"
    And the response JSON field "items.1.name" equals "@mapped:ExtSearchA"

  @D38 @D68 @D137 @D182 @D52 @D21 @Q2 @negative
  Scenario: External search validates the oneOf shape, arrays and URI elements
    When I search external vocabularies with JSON
      """
      {}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "body"
    When I search external vocabularies with JSON
      """
      {"namespaceUri": "https://example.org/a", "aliasUri": "https://example.org/b"}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "body"
    When I search external vocabularies with JSON
      """
      {"namespaceUri": "https://example.org/a", "namespaceUris": ["https://example.org/a"]}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "body"
    When I search external vocabularies with JSON
      """
      {"namespaceUris": []}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "namespaceUris"
    When I search external vocabularies with JSON
      """
      {"aliasUris": []}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "aliasUris"
    When I search external vocabularies with JSON
      """
      {"namespaceUris": ["not-a-uri"]}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "namespaceUris[0]"
    When I search external vocabularies with 60 namespaceUris and 41 aliasUris
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "aliasUris"
    When I search external vocabularies with 101 namespaceUris
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "body" named "namespaceUris"
    When I search external vocabularies with 100 namespaceUris
    Then the response status is 200
    When I send a POST request to "/external-vocabulary/searches?page=1" with JSON
      """
      {"namespaceUri": "https://example.org/a"}
      """
    Then the response is a problem with status 400 and type "urn:problem-type:belgif:badRequest"
    And the response has an issue in "query" named "page"
