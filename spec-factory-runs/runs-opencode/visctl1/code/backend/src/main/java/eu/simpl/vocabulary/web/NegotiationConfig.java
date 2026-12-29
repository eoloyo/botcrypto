package eu.simpl.vocabulary.web;

import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.accept.HeaderContentNegotiationStrategy;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.servlet.config.annotation.ContentNegotiationConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * D63, D127, D151: a JSON operation accepts application/problem+json in Accept, but a success
 * answer carries application/json; only an error carries application/problem+json. Error answers
 * set their content type explicitly (ProblemHandler, ProblemWriter), so mapping the accepted
 * problem+json range to application/json here touches successes only.
 */
@Configuration
public class NegotiationConfig implements WebMvcConfigurer {

    @Override
    public void configureContentNegotiation(ContentNegotiationConfigurer configurer) {
        configurer.strategies(List.of(new SuccessNegotiationStrategy()));
    }
}

/** Maps an accepted application/problem+json range to application/json for successes (D151). */
class SuccessNegotiationStrategy extends HeaderContentNegotiationStrategy {

    @Override
    public List<MediaType> resolveMediaTypes(NativeWebRequest request) throws HttpMediaTypeNotAcceptableException {
        return super.resolveMediaTypes(request).stream()
                .map(type -> "problem+json".equals(type.getSubtype()) ? MediaType.APPLICATION_JSON : type)
                .toList();
    }
}
