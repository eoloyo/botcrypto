package eu.simpl.vocabularymanager.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import eu.simpl.vocabularymanager.error.ProblemException;
import eu.simpl.vocabularymanager.security.RealmKeyProvider;
import eu.simpl.vocabularymanager.store.VocabularyRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

class HealthControllerTest {

    private final VocabularyRepository repository = mock(VocabularyRepository.class);
    private final RealmKeyProvider keyProvider = mock(RealmKeyProvider.class);
    private final HealthController controller = new HealthController(repository, keyProvider);

    private static Map<String, Object> bodyOf(ResponseEntity<Map<String, Object>> response) {
        return response.getBody();
    }

    @Test
    void downWhenTheStoreDoesNotAnswer() {
        when(repository.storeAnswers()).thenReturn(false);
        ResponseEntity<Map<String, Object>> response = controller.getHealth(new MockHttpServletRequest());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals("DOWN", bodyOf(response).get("status"));
    }

    @Test
    void upWhenKeysAreLoaded() {
        when(repository.storeAnswers()).thenReturn(true);
        when(keyProvider.hasKeys()).thenReturn(true);
        ResponseEntity<Map<String, Object>> response = controller.getHealth(new MockHttpServletRequest());
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("UP", bodyOf(response).get("status"));
    }

    @Test
    void upWhenKeysWereNeverFetched() {
        when(repository.storeAnswers()).thenReturn(true);
        when(keyProvider.hasKeys()).thenReturn(false);
        when(keyProvider.neverFetched()).thenReturn(true);
        ResponseEntity<Map<String, Object>> response = controller.getHealth(new MockHttpServletRequest());
        assertEquals("UP", bodyOf(response).get("status"));
    }

    @Test
    void degradedWhenTheLastFetchFailedAndTheProviderDoesNotAnswer() {
        when(repository.storeAnswers()).thenReturn(true);
        when(keyProvider.hasKeys()).thenReturn(false);
        when(keyProvider.neverFetched()).thenReturn(false);
        when(keyProvider.lastFetchFailed()).thenReturn(true);
        when(keyProvider.probe()).thenReturn(false);
        ResponseEntity<Map<String, Object>> response = controller.getHealth(new MockHttpServletRequest());
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("DEGRADED", bodyOf(response).get("status"));
    }

    @Test
    void upWhenTheProviderAnswersAgain() {
        when(repository.storeAnswers()).thenReturn(true);
        when(keyProvider.hasKeys()).thenReturn(false);
        when(keyProvider.neverFetched()).thenReturn(false);
        when(keyProvider.lastFetchFailed()).thenReturn(true);
        when(keyProvider.probe()).thenReturn(true);
        ResponseEntity<Map<String, Object>> response = controller.getHealth(new MockHttpServletRequest());
        assertEquals("UP", bodyOf(response).get("status"));
    }

    @Test
    void upWhenTheLastFetchSucceededWithoutKeys() {
        when(repository.storeAnswers()).thenReturn(true);
        when(keyProvider.hasKeys()).thenReturn(false);
        when(keyProvider.neverFetched()).thenReturn(false);
        when(keyProvider.lastFetchFailed()).thenReturn(false);
        ResponseEntity<Map<String, Object>> response = controller.getHealth(new MockHttpServletRequest());
        assertEquals("UP", bodyOf(response).get("status"));
    }

    @Test
    void unknownQueryParamsAreRejected() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setQueryString("foo=1");
        ProblemException ex = assertThrows(ProblemException.class, () -> controller.getHealth(request));
        assertEquals(400, ex.status());
    }
}
