package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.junit.jupiter.api.Test;

class ProblemErrorReportValveTest {
  private final ProblemErrorReportValve valve = new ProblemErrorReportValve();
  private final Request request = mock(Request.class);

  @Test
  void writesProblemJsonForEveryMappedStatus() throws Exception {
    for (int status : new int[] {400, 404, 405, 413, 414, 431, 500, 503, 418}) {
      Response response = mock(Response.class);
      ByteArrayOutputStream body = new ByteArrayOutputStream();
      when(response.getStatus()).thenReturn(status);
      when(response.isCommitted()).thenReturn(false);
      when(response.getOutputStream()).thenReturn(outputStream(body));
      valve.report(request, response, null);
      verify(response).resetBuffer();
      verify(response).setStatus(status);
      verify(response).setContentType("application/problem+json");
      verify(response).flushBuffer();
      JsonNode problem = new ObjectMapper().readTree(body.toByteArray());
      assertEquals(status, problem.get("status").asInt());
      assertTrue(problem.get("type").asText().startsWith("urn:problem-type:"));
      assertNotNull(problem.get("title"));
      assertNotNull(problem.get("detail"));
    }
  }

  @Test
  void leavesSuccessfulAndCommittedResponsesAlone() throws Exception {
    Response successful = mock(Response.class);
    when(successful.getStatus()).thenReturn(302);
    valve.report(request, successful, null);
    verify(successful, never()).resetBuffer();
    verify(successful, never()).getOutputStream();
    Response committed = mock(Response.class);
    when(committed.getStatus()).thenReturn(400);
    when(committed.isCommitted()).thenReturn(true);
    valve.report(request, committed, null);
    verify(committed, never()).resetBuffer();
    verify(committed, never()).getOutputStream();
  }

  @Test
  void marksResponseAsErrorWhenWritingFails() throws Exception {
    Response response = mock(Response.class);
    when(response.getStatus()).thenReturn(400);
    when(response.isCommitted()).thenReturn(false);
    when(response.getOutputStream()).thenThrow(new IOException("broken"));
    valve.report(request, response, null);
    verify(response).setError();
  }

  private static ServletOutputStream outputStream(ByteArrayOutputStream body) {
    return new ServletOutputStream() {
      @Override
      public void write(int value) {
        body.write(value);
      }

      @Override
      public boolean isReady() {
        return true;
      }

      @Override
      public void setWriteListener(WriteListener listener) {}
    };
  }
}
