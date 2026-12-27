package eu.europa.ec.simpl.vocabularymanager.web;

import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class MultipartSupport {
    public record PartData(String name, String fileName, byte[] content, String contentType) {
        public PartData(String name, String fileName, byte[] content) {
            this(name, fileName, content, null);
        }

        public String text() {
            return new String(content, StandardCharsets.UTF_8);
        }
    }

    public List<PartData> readParts(HttpServletRequest request) {
        try {
            java.util.Collection<Part> parts = request.getParts();
            if (parts == null) return List.of();
            List<PartData> result = new ArrayList<>();
            for (Part part : parts) {
                String name = part.getName();
                if (name == null) name = "";
                byte[] content = part.getInputStream().readAllBytes();
                String contentType = part.getContentType();
                if ("vocabularyFile".equals(name) && contentType != null && !contentType.isBlank()) {
                    String base = contentType.contains(";")
                            ? contentType.substring(0, contentType.indexOf(';')).trim()
                            : contentType.trim();
                    if (!"text/turtle".equalsIgnoreCase(base)) {
                        throw ProblemException.unsupportedMediaType();
                    }
                }
                result.add(new PartData(name, part.getSubmittedFileName(), content, contentType));
            }
            return result;
        } catch (ProblemException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            if (isSizeException(exception)) {
                throw ProblemException.payloadTooLarge("The request body is larger than 6 MB.", null);
            }
            if (exception instanceof IllegalStateException) {
                throw ProblemException.badRequest("The multipart request is not valid.");
            }
            throw exception;
        } catch (ServletException | IOException exception) {
            if (isSizeException(exception)) {
                throw ProblemException.payloadTooLarge("The request body is larger than 6 MB.", null);
            }
            throw ProblemException.badRequest("The multipart request is not valid.");
        }
    }

    private boolean isSizeException(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            String name = current.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT);
            String message = current.getMessage();
            if (name.contains("sizelimit") || name.contains("sizelimitexceeded")) return true;
            if (message != null) {
                String lower = message.toLowerCase(java.util.Locale.ROOT);
                if (lower.contains("exceeds its maximum permitted size")
                        || lower.contains("size limit")
                        || lower.contains("maximum size")
                        || lower.contains("too large")) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }
}
