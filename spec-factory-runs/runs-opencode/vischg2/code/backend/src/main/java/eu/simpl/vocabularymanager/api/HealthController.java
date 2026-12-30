package eu.simpl.vocabularymanager.api;

import eu.simpl.vocabularymanager.security.RealmKeyProvider;
import eu.simpl.vocabularymanager.store.VocabularyRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /v1/health, outside the access rules (D17). 503 DOWN when the store does not answer within
 * 2 s; 200 DEGRADED when the store answers but no realm keys are loaded and the identity provider
 * does not answer; otherwise 200 UP (D44, D108, D134). Health never fetches keys (D134).
 */
@RestController
@RequestMapping("/v1")
public class HealthController {

    private final VocabularyRepository repository;
    private final RealmKeyProvider keyProvider;

    public HealthController(VocabularyRepository repository, RealmKeyProvider keyProvider) {
        this.repository = repository;
        this.keyProvider = keyProvider;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> getHealth(HttpServletRequest request) {
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), java.util.List.of());
        if (!repository.storeAnswers()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body("DOWN"));
        }
        if (keyProvider.hasKeys() || keyProvider.neverFetched()) {
            return ResponseEntity.ok(body("UP"));
        }
        // No keys loaded after a failed fetch: DEGRADED only when Keycloak does not answer (D44).
        if (keyProvider.lastFetchFailed() && !keyProvider.probe()) {
            return ResponseEntity.ok(body("DEGRADED"));
        }
        return ResponseEntity.ok(body("UP"));
    }

    private static Map<String, Object> body(String status) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", status);
        return m;
    }
}
