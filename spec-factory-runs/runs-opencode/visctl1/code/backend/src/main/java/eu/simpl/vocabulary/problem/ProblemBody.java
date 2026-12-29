package eu.simpl.vocabulary.problem;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** The problem+json body as the contract writes it (RFC 9457 with Belgif issues). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProblemBody(String type, String href, String title, int status, String detail, String instance,
                          List<Issue> issues, Boolean truncated) {
}
