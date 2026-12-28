package eu.simpl.vocabularymanager.service;

import eu.simpl.vocabularymanager.api.Dtos;
import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.security.RealmKeyManager;
import eu.simpl.vocabularymanager.store.StoreClient;
import org.springframework.stereotype.Service;

@Service
public class HealthService {
  private final StoreClient storeClient;
  private final RealmKeyManager keyManager;
  private final AppProperties props;

  public HealthService(StoreClient storeClient, RealmKeyManager keyManager, AppProperties props) {
    this.storeClient = storeClient;
    this.keyManager = keyManager;
    this.props = props;
  }

  public record Result(int status, Dtos.HealthResponse body) {}

  public Result check() {
    try {
      storeClient.queryOnce("SELECT ?s WHERE { ?s ?p ?o } LIMIT 1", props.storeHealthTimeoutMs());
    } catch (RuntimeException e) {
      return new Result(503, new Dtos.HealthResponse("DOWN"));
    }
    if (keyManager.degraded()) {
      return new Result(200, new Dtos.HealthResponse("DEGRADED"));
    }
    return new Result(200, new Dtos.HealthResponse("UP"));
  }
}
