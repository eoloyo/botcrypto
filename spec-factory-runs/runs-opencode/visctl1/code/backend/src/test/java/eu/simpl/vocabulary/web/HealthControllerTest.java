package eu.simpl.vocabulary.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import eu.simpl.vocabulary.problem.ProblemException;
import eu.simpl.vocabulary.security.TokenService;
import eu.simpl.vocabulary.store.StoreClient;
import eu.simpl.vocabulary.web.Dto.HealthResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

@ExtendWith(MockitoExtension.class)
class HealthControllerTest {

    @Mock
    private StoreClient store;
    @Mock
    private TokenService tokenService;

    private HealthController controller() {
        return new HealthController(store, tokenService, WebTestSupport.newRequestSupport());
    }

    @Test
    void upWhenStoreAnswersAndKeysAreOk() {
        when(store.storeAnswers()).thenReturn(true);
        when(tokenService.keyState()).thenReturn(TokenService.KeyState.OK);

        ResponseEntity<HealthResponse> answer = controller().health(new MockHttpServletRequest());

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(answer.getBody().status()).isEqualTo("UP");
    }

    @Test
    void upWhenKeysWereNeverFetched() {
        when(store.storeAnswers()).thenReturn(true);
        when(tokenService.keyState()).thenReturn(TokenService.KeyState.NEVER_FETCHED);

        ResponseEntity<HealthResponse> answer = controller().health(new MockHttpServletRequest());

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(answer.getBody().status()).isEqualTo("UP");
    }

    @Test
    void degradedWhenKeyStateFailed() {
        when(store.storeAnswers()).thenReturn(true);
        when(tokenService.keyState()).thenReturn(TokenService.KeyState.FAILED);

        ResponseEntity<HealthResponse> answer = controller().health(new MockHttpServletRequest());

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(answer.getBody().status()).isEqualTo("DEGRADED");
    }

    @Test
    void downWhenStoreDoesNotAnswer() {
        when(store.storeAnswers()).thenReturn(false);

        ResponseEntity<HealthResponse> answer = controller().health(new MockHttpServletRequest());

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(answer.getBody().status()).isEqualTo("DOWN");
        // The store check runs before the key state check.
        verify(tokenService, never()).keyState();
    }

    @Test
    void rejectsAnyQueryParameter() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setQueryString("verbose=true");

        ProblemException ex = WebTestSupport.catchProblem(() -> controller().health(request));

        assertThat(ex.getStatus()).isEqualTo(400);
        WebTestSupport.assertSingleIssue(ex, "query", "verbose");
    }
}
