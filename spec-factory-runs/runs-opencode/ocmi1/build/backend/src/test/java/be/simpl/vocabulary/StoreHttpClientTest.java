package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;

class StoreHttpClientTest {
  @AfterEach
  void clearMdc() {
    MDC.clear();
  }

  @Test
  void addsBasicAuthenticationAndTraceHeaders() throws Exception {
    HttpClient delegate = mock(HttpClient.class);
    HttpResponse<String> response = mock(HttpResponse.class);
    doReturn(response).when(delegate).send(any(), any());
    StoreHttpClient client = new StoreHttpClient(delegate, "user", "password");
    MDC.put("traceparent", "00-0123456789abcdef0123456789abcdef-0123456789abcdef-01");
    MDC.put("correlationId", "correlation");
    HttpRequest request =
        HttpRequest.newBuilder(java.net.URI.create("https://example.com/store"))
            .timeout(Duration.ofSeconds(3))
            .version(HttpClient.Version.HTTP_2)
            .expectContinue(true)
            .header("X-Test", "value")
            .header("Authorization", "old")
            .POST(HttpRequest.BodyPublishers.ofString("body"))
            .build();
    assertSame(response, client.send(request, HttpResponse.BodyHandlers.ofString()));
    ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
    verify(delegate).send(captor.capture(), any());
    HttpRequest sent = captor.getValue();
    assertEquals(
        "Basic dXNlcjpwYXNzd29yZA==", sent.headers().firstValue("Authorization").orElseThrow());
    assertEquals("value", sent.headers().firstValue("X-Test").orElseThrow());
    assertEquals(MDC.get("traceparent"), sent.headers().firstValue("traceparent").orElseThrow());
    assertEquals("correlation", sent.headers().firstValue("X-Correlation-Id").orElseThrow());
    assertEquals(Duration.ofSeconds(3), sent.timeout().orElseThrow());
    assertEquals(HttpClient.Version.HTTP_2, sent.version().orElseThrow());
    assertTrue(sent.expectContinue());
    assertTrue(sent.bodyPublisher().isPresent());
  }

  @Test
  void supportsRequestsWithoutOptionalValuesAndAsyncCalls() throws Exception {
    HttpClient delegate = mock(HttpClient.class);
    HttpResponse<String> response = mock(HttpResponse.class);
    doReturn(CompletableFuture.completedFuture(response)).when(delegate).sendAsync(any(), any());
    doReturn(CompletableFuture.completedFuture(response))
        .when(delegate)
        .sendAsync(any(), any(), any());
    StoreHttpClient client = new StoreHttpClient(delegate, "user", "password");
    HttpRequest request =
        HttpRequest.newBuilder(java.net.URI.create("https://example.com/store")).GET().build();
    assertSame(response, client.sendAsync(request, HttpResponse.BodyHandlers.ofString()).join());
    assertSame(
        response,
        client
            .sendAsync(
                request,
                HttpResponse.BodyHandlers.ofString(),
                (initiatingRequest, pushPromiseResponse, handler) -> {})
            .join());
    ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
    verify(delegate).sendAsync(captor.capture(), any());
    verify(delegate).sendAsync(any(), any(), any());
    assertTrue(captor.getValue().timeout().isEmpty());
    assertTrue(captor.getValue().version().isEmpty());
    assertFalse(captor.getValue().expectContinue());
    assertNull(MDC.get("traceparent"));
    assertTrue(captor.getValue().headers().firstValue("traceparent").isEmpty());
    assertTrue(captor.getValue().headers().firstValue("X-Correlation-Id").isEmpty());
    assertEquals(
        "Basic dXNlcjpwYXNzd29yZA==",
        captor.getValue().headers().firstValue("Authorization").orElseThrow());
  }

  @Test
  void delegatesClientConfiguration() throws Exception {
    HttpClient delegate = mock(HttpClient.class);
    CookieHandler cookies = mock(CookieHandler.class);
    ProxySelector proxy = mock(ProxySelector.class);
    Authenticator authenticator = mock(Authenticator.class);
    SSLContext sslContext = mock(SSLContext.class);
    SSLParameters sslParameters = new SSLParameters();
    Executor executor = Runnable::run;
    when(delegate.cookieHandler()).thenReturn(Optional.of(cookies));
    when(delegate.connectTimeout()).thenReturn(Optional.of(Duration.ofSeconds(2)));
    when(delegate.followRedirects()).thenReturn(HttpClient.Redirect.NORMAL);
    when(delegate.proxy()).thenReturn(Optional.of(proxy));
    when(delegate.authenticator()).thenReturn(Optional.of(authenticator));
    when(delegate.sslContext()).thenReturn(sslContext);
    when(delegate.sslParameters()).thenReturn(sslParameters);
    when(delegate.version()).thenReturn(HttpClient.Version.HTTP_1_1);
    when(delegate.executor()).thenReturn(Optional.of(executor));
    StoreHttpClient client = new StoreHttpClient(delegate, "user", "password");
    assertSame(cookies, client.cookieHandler().orElseThrow());
    assertEquals(Duration.ofSeconds(2), client.connectTimeout().orElseThrow());
    assertEquals(HttpClient.Redirect.NORMAL, client.followRedirects());
    assertSame(proxy, client.proxy().orElseThrow());
    assertSame(authenticator, client.authenticator().orElseThrow());
    assertSame(sslContext, client.sslContext());
    assertSame(sslParameters, client.sslParameters());
    assertEquals(HttpClient.Version.HTTP_1_1, client.version());
    assertSame(executor, client.executor().orElseThrow());
  }
}
