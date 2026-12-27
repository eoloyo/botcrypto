package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.multipart.MultipartException;

class ApiExceptionHandlerTest {
  private final VocabularyStore store = mock(VocabularyStore.class);
  private final ApiExceptionHandler handler = new ApiExceptionHandler(store);

  @Test
  void mapsProblemStoreAndUnexpectedFailures() {
    assertEquals(
        400, handler.problem(Problems.badRequest("body", "name", "Bad")).getStatusCode().value());
    VocabularyStore.StoreFailure down =
        new VocabularyStore.StoreFailure(false, true, new java.io.IOException("down"));
    assertEquals(503, handler.store(down).getStatusCode().value());
    assertEquals("5", handler.store(down).getHeaders().getFirst("Retry-After"));
    when(store.storeUserForLog()).thenReturn("vocabulary-update");
    VocabularyStore.StoreFailure rejected =
        new VocabularyStore.StoreFailure(true, false, new RuntimeException("rejected"));
    assertEquals(500, handler.store(rejected).getStatusCode().value());
    assertEquals(
        500, handler.unexpected(new IllegalStateException("failure")).getStatusCode().value());
    assertEquals(404, handler.notFound().getStatusCode().value());
  }

  @Test
  void mapsMultipartFailures() {
    assertEquals(
        413, handler.multipart(new MultipartException("size exceeded")).getStatusCode().value());
    assertEquals(
        413,
        handler
            .multipart(new MultipartException("wrapper", new SizeLimitException()))
            .getStatusCode()
            .value());
    assertEquals(
        400, handler.multipart(new MultipartException("malformed")).getStatusCode().value());
  }

  @Test
  void mapsEveryErrorStatus() {
    assertError(null, 500);
    assertError(400, 400);
    assertError(404, 404);
    assertError(405, 405);
    assertError(413, 413);
    assertError(414, 414);
    assertError(431, 431);
    assertError(401, 401);
    assertError(403, 403);
    assertError(406, 406);
    assertError(415, 415);
    assertError(500, 500);
    assertError(499, 499);
    assertError(503, 500);
  }

  private void assertError(Integer input, int expected) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    if (input != null) {
      request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, input);
    }
    assertEquals(expected, handler.error(request).getStatusCode().value());
  }

  private static class SizeLimitException extends RuntimeException {}
}
