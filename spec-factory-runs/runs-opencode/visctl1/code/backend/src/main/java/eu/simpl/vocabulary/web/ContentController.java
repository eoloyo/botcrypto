package eu.simpl.vocabulary.web;

import eu.simpl.vocabulary.domain.VocabularyService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The content downloads of D29, D70: the stored Turtle bytes as uploaded, text/turtle, no charset. */
@RestController
public class ContentController {

    private static final MediaType TURTLE = MediaType.parseMediaType("text/turtle");

    private final VocabularyService service;
    private final RequestSupport support;

    public ContentController(VocabularyService service, RequestSupport support) {
        this.service = service;
        this.support = support;
    }

    @GetMapping("/v1/content/{vocabularyName}")
    public ResponseEntity<byte[]> download(@PathVariable String vocabularyName, HttpServletRequest request) {
        support.checkName(vocabularyName, "vocabularyName");
        support.checkNoQuery(request);
        VocabularyService.Content content = service.content(vocabularyName, null);
        return turtle(content);
    }

    @GetMapping("/v1/content/{vocabularyName}/versions/{version}")
    public ResponseEntity<byte[]> downloadVersion(@PathVariable String vocabularyName, @PathVariable String version,
                                                  HttpServletRequest request) {
        support.checkName(vocabularyName, "vocabularyName");
        int v = support.checkVersion(version);
        support.checkNoQuery(request);
        VocabularyService.Content content = service.content(vocabularyName, v);
        return turtle(content);
    }

    static ResponseEntity<byte[]> turtle(VocabularyService.Content content) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/turtle"))
                .header("Content-Disposition", "attachment; filename=\"" + content.filename() + "\"")
                .body(content.bytes());
    }
}
