package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class StrictRequestWrapperTest {
  @Test
  void preservesRawQueryOrderRepetitionAndPlusSigns() {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setQueryString("name=A+B&space=A%20B&name=Second&empty&bad=%ZZ");
    StrictRequestWrapper wrapper = new StrictRequestWrapper(request);
    assertEquals(List.of("name", "space", "empty", "bad"), wrapper.parameterOrder());
    assertEquals(List.of("A+B", "Second"), wrapper.strictParameters().get("name"));
    assertEquals("A B", wrapper.strictParameters().get("space").getFirst());
    assertEquals("", wrapper.strictParameters().get("empty").getFirst());
    assertEquals("%ZZ", wrapper.strictParameters().get("bad").getFirst());
    assertEquals("A+B", wrapper.getParameter("name"));
    assertArrayEquals(new String[] {"A+B", "Second"}, wrapper.getParameterValues("name"));
    assertEquals("Second", wrapper.getParameterMap().get("name")[1]);
    assertNull(wrapper.getParameter("missing"));
    assertNull(wrapper.getParameterValues("missing"));
    assertEquals(
        List.copyOf(wrapper.strictParameters().keySet()),
        Collections.list(wrapper.getParameterNames()));
    assertEquals(2, wrapper.getParameterMap().get("name").length);
  }

  @Test
  void handlesNoQueryAndOverridesAccept() {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("Accept", "text/plain");
    StrictRequestWrapper wrapper = new StrictRequestWrapper(request);
    assertTrue(wrapper.strictParameters().isEmpty());
    assertTrue(wrapper.parameterOrder().isEmpty());
    assertEquals("text/plain", wrapper.getHeader("accept"));
    wrapper.setAccept("application/json, application/problem+json");
    assertEquals("application/json, application/problem+json", wrapper.getHeader("Accept"));
    assertEquals(
        "application/json, application/problem+json",
        Collections.list(wrapper.getHeaders("ACCEPT")).getFirst());
    assertTrue(
        Collections.list(wrapper.getHeaderNames()).stream().anyMatch("Accept"::equalsIgnoreCase));
    MockHttpServletRequest withoutAccept = new MockHttpServletRequest();
    StrictRequestWrapper added = new StrictRequestWrapper(withoutAccept);
    added.setAccept("application/json");
    assertTrue(Collections.list(added.getHeaderNames()).contains("Accept"));
  }
}
