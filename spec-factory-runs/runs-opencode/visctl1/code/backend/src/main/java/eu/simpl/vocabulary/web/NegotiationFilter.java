package eu.simpl.vocabulary.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * API-39: every negotiated answer carries Vary: Accept. The success content type itself is decided
 * in NegotiationConfig (D151).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class NegotiationFilter extends OncePerRequestFilter {

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getDispatcherType() == jakarta.servlet.DispatcherType.ERROR;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (response.getHeader("Vary") == null) {
            response.setHeader("Vary", "Accept");
        }
        chain.doFilter(request, response);
    }
}
