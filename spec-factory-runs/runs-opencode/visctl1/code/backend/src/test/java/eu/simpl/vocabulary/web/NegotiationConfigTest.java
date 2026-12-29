package eu.simpl.vocabulary.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.ServletWebRequest;

/** D151: problem+json is accepted on a JSON operation, a success carries application/json. */
class NegotiationConfigTest {

    private final SuccessNegotiationStrategy strategy = new SuccessNegotiationStrategy();

    private List<MediaType> resolve(String accept) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (accept != null) {
            request.addHeader("Accept", accept);
        }
        return strategy.resolveMediaTypes(new ServletWebRequest(request));
    }

    @Test
    void problemJsonIsAcceptedAsJsonForASuccess() throws Exception {
        assertThat(resolve("application/problem+json")).containsExactly(MediaType.APPLICATION_JSON);
    }

    @Test
    void jsonAndWildcardRangesPassThrough() throws Exception {
        assertThat(resolve("application/json")).containsExactly(MediaType.APPLICATION_JSON);
        assertThat(resolve("*/*")).containsExactly(MediaType.ALL);
        assertThat(resolve("application/*")).containsExactly(MediaType.parseMediaType("application/*"));
        assertThat(resolve(null)).containsExactly(MediaType.ALL);
    }

    @Test
    void aListOfRangesKeepsItsOrder() throws Exception {
        assertThat(resolve("application/problem+json, text/turtle"))
                .containsExactly(MediaType.APPLICATION_JSON, MediaType.parseMediaType("text/turtle"));
    }

    @Test
    void theFilterAddsVaryAccept() throws Exception {
        NegotiationFilter filter = new NegotiationFilter();
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> { });
        assertThat(response.getHeader("Vary")).isEqualTo("Accept");
    }

    @Test
    void theFilterKeepsAnExistingVary() throws Exception {
        NegotiationFilter filter = new NegotiationFilter();
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setHeader("Vary", "Origin");
        filter.doFilter(request, response, (req, res) -> { });
        assertThat(response.getHeader("Vary")).isEqualTo("Origin");
    }
}
