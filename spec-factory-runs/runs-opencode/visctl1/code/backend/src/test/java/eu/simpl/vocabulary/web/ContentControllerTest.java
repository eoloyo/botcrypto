package eu.simpl.vocabulary.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import eu.simpl.vocabulary.domain.VocabularyService;
import eu.simpl.vocabulary.problem.ProblemException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

@ExtendWith(MockitoExtension.class)
class ContentControllerTest {

    @Mock
    private VocabularyService service;

    private ContentController controller() {
        return new ContentController(service, WebTestSupport.newRequestSupport());
    }

    private static MockHttpServletRequest request(String query) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setQueryString(query);
        return request;
    }

    @Test
    void downloadsTheLatestContentAsTurtle() {
        byte[] bytes = "@prefix a: <http://a/> .".getBytes(StandardCharsets.UTF_8);
        when(service.content("Abc", null))
                .thenReturn(new VocabularyService.Content(bytes, "Abc.ttl"));

        ResponseEntity<byte[]> answer = controller().download("Abc", request(null));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(answer.getHeaders().getContentType().toString()).isEqualTo("text/turtle");
        assertThat(answer.getHeaders().getFirst("Content-Disposition"))
                .isEqualTo("attachment; filename=\"Abc.ttl\"");
        assertThat(answer.getBody()).isEqualTo(bytes);
        verify(service).content("Abc", null);
    }

    @Test
    void downloadsAVersionContent() {
        byte[] bytes = "<http://a> <http://b> <http://c> .".getBytes(StandardCharsets.UTF_8);
        when(service.content("Abc", 2))
                .thenReturn(new VocabularyService.Content(bytes, "Abc-v2.ttl"));

        ResponseEntity<byte[]> answer = controller().downloadVersion("Abc", "2", request(null));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(answer.getHeaders().getFirst("Content-Disposition"))
                .isEqualTo("attachment; filename=\"Abc-v2.ttl\"");
        assertThat(answer.getBody()).isEqualTo(bytes);
        verify(service).content("Abc", 2);
    }

    @Test
    void rejectsAnInvalidVocabularyName() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> controller().download("ab", request(null)));

        assertThat(ex.getStatus()).isEqualTo(400);
        WebTestSupport.assertSingleIssue(ex, "path", "vocabularyName");
        verify(service, never()).content(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rejectsALowercaseName() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> controller().download("abc", request(null)));

        assertThat(ex.getStatus()).isEqualTo(400);
        WebTestSupport.assertSingleIssue(ex, "path", "vocabularyName");
    }

    @Test
    void rejectsAnyQueryParameterOnDownload() {
        MockHttpServletRequest request = request("download=true");

        ProblemException ex = WebTestSupport.catchProblem(() -> controller().download("Abc", request));

        assertThat(ex.getStatus()).isEqualTo(400);
        WebTestSupport.assertSingleIssue(ex, "query", "download");
    }

    @Test
    void rejectsANonNumericVersion() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> controller().downloadVersion("Abc", "abc", request(null)));

        assertThat(ex.getStatus()).isEqualTo(400);
        WebTestSupport.assertSingleIssue(ex, "path", "version");
    }

    @Test
    void rejectsVersionZero() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> controller().downloadVersion("Abc", "0", request(null)));

        assertThat(ex.getStatus()).isEqualTo(400);
        WebTestSupport.assertSingleIssue(ex, "path", "version");
    }

    @Test
    void checksTheNameBeforeTheVersionBeforeTheQuery() {
        // Invalid name wins over an invalid version.
        ProblemException nameFirst = WebTestSupport.catchProblem(
                () -> controller().downloadVersion("ab", "x", request("a=1")));
        WebTestSupport.assertSingleIssue(nameFirst, "path", "vocabularyName");

        // Invalid version wins over a query parameter.
        ProblemException versionFirst = WebTestSupport.catchProblem(
                () -> controller().downloadVersion("Abc", "x", request("a=1")));
        WebTestSupport.assertSingleIssue(versionFirst, "path", "version");
    }
}
