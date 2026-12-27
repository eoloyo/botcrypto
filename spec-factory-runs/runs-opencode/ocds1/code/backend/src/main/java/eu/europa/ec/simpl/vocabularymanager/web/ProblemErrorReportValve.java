package eu.europa.ec.simpl.vocabularymanager.web;

import java.io.IOException;
import java.util.UUID;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.ErrorReportValve;

public class ProblemErrorReportValve extends ErrorReportValve {

    @Override
    protected void report(Request request, Response response, Throwable throwable) {
        int status = response.getStatus();
        if (status < 400 || response.getContentWritten() > 0) {
            return;
        }
        if (!response.setErrorReported()) {
            return;
        }
        String type;
        String title;
        String detail;
        if (status == 413) {
            type = "urn:problem-type:simpl:payloadTooLarge";
            title = "Payload Too Large";
            detail = "The request body is larger than 6 MB.";
        } else if (status == 414) {
            type = "urn:problem-type:belgif:badRequest";
            title = "URI Too Long";
            detail = "The request URL is too long.";
        } else if (status == 431) {
            type = "urn:problem-type:belgif:badRequest";
            title = "Request Header Fields Too Large";
            detail = "The request headers are too large.";
        } else if (status == 405) {
            type = "urn:problem-type:belgif:methodNotAllowed";
            title = "Method Not Allowed";
            detail = "The HTTP method is not allowed for this path.";
        } else if (status >= 500) {
            type = "urn:problem-type:belgif:internalServerError";
            title = status == 505 ? "HTTP Version Not Supported" : "Internal Server Error";
            detail = status == 505 ? "The HTTP version is not supported." : "Internal Server Error";
        } else {
            type = "urn:problem-type:belgif:badRequest";
            title = "Bad Request";
            detail = "The request is not valid.";
        }
        String body = "{\"type\":\"" + type + "\",\"title\":\"" + title + "\",\"status\":" + status
                + ",\"detail\":\"" + detail + "\",\"instance\":\"urn:uuid:"
                + UUID.randomUUID() + "\"}";
        try {
            response.setStatus(status);
            response.setContentType("application/problem+json");
            response.getCoyoteResponse().setCharacterEncoding(null);
            byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            response.setContentLength(bytes.length);
            response.getOutputStream().write(bytes);
            response.getOutputStream().flush();
        } catch (IOException | IllegalStateException ignored) {
            // The connection is already closing.
        }
    }
}
