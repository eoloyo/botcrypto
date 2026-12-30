package eu.simpl.vocabularymanager.api;

import eu.simpl.vocabularymanager.domain.VocabularyService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The content downloads: the stored Turtle bytes as uploaded, text/turtle without charset (D29, D70). */
@RestController
@RequestMapping("/v1")
public class ContentController {

    private final VocabularyService service;

    public ContentController(VocabularyService service) {
        this.service = service;
    }

    @GetMapping("/content/{vocabularyName}")
    public void downloadVocabulary(
            @PathVariable String vocabularyName, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        String name = ApiSupport.pathName(vocabularyName, "vocabularyName");
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), java.util.List.of());
        byte[] content = service.getContentOr404(name, null);
        writeTurtle(response, content, name + ".ttl");
    }

    @GetMapping("/content/{vocabularyName}/versions/{version}")
    public void downloadVocabularyVersion(
            @PathVariable String vocabularyName,
            @PathVariable String version,
            HttpServletRequest request,
            HttpServletResponse response)
            throws IOException {
        String name = ApiSupport.pathName(vocabularyName, "vocabularyName");
        int number = ApiSupport.pathVersion(version);
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), java.util.List.of());
        byte[] content = service.getContentOr404(name, number);
        writeTurtle(response, content, name + "-v" + number + ".ttl");
    }

    static void writeTurtle(HttpServletResponse response, byte[] content, String filename) throws IOException {
        response.setStatus(200);
        response.setContentType("text/turtle");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + filename + "\"");
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
        response.flushBuffer();
    }
}
