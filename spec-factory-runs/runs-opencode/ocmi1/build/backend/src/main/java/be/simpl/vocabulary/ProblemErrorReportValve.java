package be.simpl.vocabulary;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.ErrorReportValve;

public class ProblemErrorReportValve extends ErrorReportValve {
  private static final ObjectMapper MAPPER = new ObjectMapper();

  @Override
  protected void report(Request request, Response response, Throwable throwable) {
    int status = response.getStatus();
    if (status < 400 || response.isCommitted()) {
      return;
    }
    String type = "urn:problem-type:simpl:httpError";
    String title = "HTTP Error";
    String detail = "The request could not be completed.";
    switch (status) {
      case 400 -> {
        type = "urn:problem-type:belgif:badRequest";
        title = "Bad Request";
        detail = "The request could not be read.";
      }
      case 404 -> {
        type = "urn:problem-type:belgif:resourceNotFound";
        title = "Resource Not Found";
        detail = "The requested path was not found.";
      }
      case 405 -> {
        type = "urn:problem-type:simpl:methodNotAllowed";
        title = "Method Not Allowed";
        detail = "Method not allowed.";
      }
      case 413 -> {
        type = "urn:problem-type:simpl:payloadTooLarge";
        title = "Payload Too Large";
        detail = "The request body is too large.";
      }
      case 414 -> {
        type = "urn:problem-type:simpl:uriTooLong";
        title = "URI Too Long";
        detail = "The request URL is too long.";
      }
      case 431 -> {
        type = "urn:problem-type:simpl:requestHeaderFieldsTooLarge";
        title = "Request Header Fields Too Large";
        detail = "The request headers are too large.";
      }
      case 500 -> {
        type = "urn:problem-type:belgif:internalServerError";
        title = "Internal Server Error";
        detail = "Internal Server Error";
      }
      case 503 -> {
        type = "urn:problem-type:belgif:serviceUnavailable";
        title = "Service Unavailable";
        detail = "The service is not available. Retry later.";
      }
      default -> {}
    }
    try {
      response.resetBuffer();
      response.setStatus(status);
      response.setContentType("application/problem+json");
      MAPPER.writeValue(
          response.getOutputStream(), Problems.problem(type, title, status, detail, null));
      response.flushBuffer();
    } catch (IOException exception) {
      response.setError();
    }
  }
}
