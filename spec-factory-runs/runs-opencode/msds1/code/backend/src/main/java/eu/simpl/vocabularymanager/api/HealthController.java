package eu.simpl.vocabularymanager.api;

import eu.simpl.vocabularymanager.service.HealthService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1")
public class HealthController {
  private final HealthService healthService;

  public HealthController(HealthService healthService) {
    this.healthService = healthService;
  }

  @GetMapping("/health")
  public ResponseEntity<Dtos.HealthResponse> health(HttpServletRequest request) {
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    HealthService.Result result = healthService.check();
    return ResponseEntity.status(result.status())
        .contentType(MediaType.APPLICATION_JSON)
        .body(result.body());
  }
}
