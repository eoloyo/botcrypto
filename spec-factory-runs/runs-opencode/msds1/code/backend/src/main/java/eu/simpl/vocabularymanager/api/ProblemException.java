package eu.simpl.vocabularymanager.api;

import java.util.List;
import java.util.Map;

public class ProblemException extends RuntimeException {
  private final Dtos.Problem problem;
  private final Map<String, String> headers;

  public ProblemException(Dtos.Problem problem) {
    this(problem, Map.of());
  }

  public ProblemException(Dtos.Problem problem, Map<String, String> headers) {
    super(problem.detail() == null ? problem.title() : problem.detail());
    this.problem = problem;
    this.headers = headers == null ? Map.of() : Map.copyOf(headers);
  }

  public Dtos.Problem problem() {
    return problem;
  }

  public Map<String, String> headers() {
    return headers;
  }

  public static ProblemException of(Dtos.Problem p) {
    return new ProblemException(p);
  }

  public static ProblemException withHeaders(Dtos.Problem p, Map<String, String> h) {
    return new ProblemException(p, h);
  }

  public static ProblemException withIssues(Dtos.Problem p, List<Dtos.Issue> issues) {
    return new ProblemException(
        new Dtos.Problem(
            p.type(),
            p.href(),
            p.title(),
            p.status(),
            p.detail(),
            p.instance(),
            issues,
            p.truncated()));
  }
}
