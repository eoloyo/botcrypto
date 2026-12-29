package eu.simpl.vocabulary.problem;

import com.fasterxml.jackson.annotation.JsonInclude;

/** One issue entry of a problem response (RFC 9457 extension, Belgif style). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Issue(String type, String href, String title, String detail, String in, String name, String value,
                    String location) {

    public static Issue of(String type, String title, String detail, String in, String name) {
        return new Issue(type, null, title, detail, in, name, null, null);
    }
}
