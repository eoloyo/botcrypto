package eu.simpl.vocabulary.config;

import eu.simpl.vocabulary.problem.ProblemHandler;
import eu.simpl.vocabulary.problem.Problems;
import java.io.IOException;
import java.util.UUID;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.ErrorReportValve;

/**
 * Catch-all of D158: when the HTTP server itself refuses a request before routing, the answer is
 * still a problem+json body in the shape of the contract, never the container's HTML error page.
 * Replaces the default ErrorReportValve of the host (see WebConfig).
 */
public class ProblemErrorReportValve extends ErrorReportValve {

    @Override
    protected void report(Request request, Response response, Throwable throwable) {
        int status = response.getStatus();
        if (status < 400 || response.isCommitted()) {
            return;
        }
        String type = switch (status) {
            case 400 -> Problems.BELGIF + "badRequest";
            case 401 -> Problems.SIMPL + "unauthorized";
            case 403 -> Problems.SIMPL + "forbidden";
            case 404 -> Problems.BELGIF + "resourceNotFound";
            case 405 -> Problems.SIMPL + "methodNotAllowed";
            case 413 -> Problems.SIMPL + "payloadTooLarge";
            case 414 -> Problems.SIMPL + "uriTooLong";
            case 431 -> Problems.SIMPL + "headersTooLarge";
            case 503 -> Problems.BELGIF + "serviceUnavailable";
            default -> Problems.BELGIF + "internalServerError";
        };
        String title = switch (status) {
            case 400 -> "Bad Request";
            case 401 -> "Unauthorized";
            case 403 -> "Forbidden";
            case 404 -> "Resource Not Found";
            case 405 -> "Method Not Allowed";
            case 413 -> "Payload Too Large";
            case 414 -> "URI Too Long";
            case 431 -> "Headers Too Large";
            case 503 -> "Service Unavailable";
            default -> "Internal Server Error";
        };
        String href = ProblemHandler.hrefFor(type);
        StringBuilder json = new StringBuilder(256);
        json.append("{\"type\":\"").append(type).append('"');
        if (href != null) {
            json.append(",\"href\":\"").append(href).append('"');
        }
        json.append(",\"title\":\"").append(title).append('"');
        json.append(",\"status\":").append(status);
        json.append(",\"detail\":\"").append(title).append('"');
        json.append(",\"instance\":\"urn:uuid:").append(UUID.randomUUID()).append("\"}");
        response.resetBuffer();
        response.setContentType("application/problem+json");
        byte[] bytes = json.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        response.setContentLength(bytes.length);
        try {
            response.getOutputStream().write(bytes);
            response.finishResponse();
        } catch (IOException e) {
            // the client is gone; nothing left to answer
        }
    }
}
