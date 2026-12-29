package eu.simpl.vocabulary.web;

import eu.simpl.vocabulary.security.TokenService;
import eu.simpl.vocabulary.store.StoreClient;
import eu.simpl.vocabulary.web.Dto.HealthResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /v1/health of D44, D108, D134, D149: no token, one bounded store call, cached key state. */
@RestController
public class HealthController {

    private final StoreClient store;
    private final TokenService tokenService;
    private final RequestSupport support;

    public HealthController(StoreClient store, TokenService tokenService, RequestSupport support) {
        this.store = store;
        this.tokenService = tokenService;
        this.support = support;
    }

    @GetMapping("/v1/health")
    public ResponseEntity<HealthResponse> health(HttpServletRequest request) {
        support.checkNoQuery(request);
        if (!store.storeAnswers()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new HealthResponse("DOWN"));
        }
        if (tokenService.keyState() == TokenService.KeyState.FAILED) {
            return ResponseEntity.ok(new HealthResponse("DEGRADED"));
        }
        return ResponseEntity.ok(new HealthResponse("UP"));
    }
}
