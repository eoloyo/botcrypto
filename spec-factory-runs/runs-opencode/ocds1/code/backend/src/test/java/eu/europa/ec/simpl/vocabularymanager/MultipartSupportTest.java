package eu.europa.ec.simpl.vocabularymanager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.web.MultipartSupport;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockPart;

class MultipartSupportTest {
    private final MultipartSupport support = new MultipartSupport();

    @Test
    void readsPartsIncludingEmptyName() throws Exception {
        HttpServletRequest request = mock(HttpServletRequest.class);
        Part named = new MockPart("name", "value".getBytes());
        MockPart file = new MockPart("vocabularyFile", "v.ttl", "ttl".getBytes());
        Part empty = mock(Part.class);
        when(empty.getName()).thenReturn("");
        when(empty.getInputStream()).thenReturn(new ByteArrayInputStream("x".getBytes()));
        when(empty.getSubmittedFileName()).thenReturn(null);
        when(request.getParts()).thenReturn(List.of(named, file, empty));
        var parts = support.readParts(request);
        assertEquals(3, parts.size());
        assertEquals("value", parts.get(0).text());
        assertEquals("v.ttl", parts.get(1).fileName());
        assertEquals("", parts.get(2).name());
    }

    @Test
    void mapsFailuresToProblems() throws Exception {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getParts()).thenThrow(new ServletException("bad", new IOException("bad")));
        ProblemException bad = assertThrows(ProblemException.class, () -> support.readParts(request));
        assertEquals(400, bad.status());

        HttpServletRequest size = mock(HttpServletRequest.class);
        when(size.getParts())
                .thenThrow(new IllegalStateException("The field exceeds its maximum permitted size of 6MB"));
        ProblemException large = assertThrows(ProblemException.class, () -> support.readParts(size));
        assertEquals(413, large.status());

        HttpServletRequest illegal = mock(HttpServletRequest.class);
        when(illegal.getParts()).thenThrow(new IllegalStateException("other"));
        assertEquals(
                400,
                assertThrows(ProblemException.class, () -> support.readParts(illegal))
                        .status());

        HttpServletRequest runtime = mock(HttpServletRequest.class);
        when(runtime.getParts()).thenThrow(new NullPointerException("x"));
        assertThrows(NullPointerException.class, () -> support.readParts(runtime));

        HttpServletRequest nullParts = mock(HttpServletRequest.class);
        when(nullParts.getParts()).thenReturn(null);
        assertTrue(support.readParts(nullParts).isEmpty());

        Part wrongType = mock(Part.class);
        when(wrongType.getName()).thenReturn("vocabularyFile");
        when(wrongType.getContentType()).thenReturn("text/plain");
        when(wrongType.getInputStream()).thenReturn(new ByteArrayInputStream("x".getBytes()));
        when(wrongType.getSubmittedFileName()).thenReturn("x.txt");
        HttpServletRequest wrongTypeReq = mock(HttpServletRequest.class);
        when(wrongTypeReq.getParts()).thenReturn(List.of(wrongType));
        assertEquals(
                415,
                assertThrows(ProblemException.class, () -> support.readParts(wrongTypeReq))
                        .status());

        Part turtleType = mock(Part.class);
        when(turtleType.getName()).thenReturn("vocabularyFile");
        when(turtleType.getContentType()).thenReturn("text/turtle; charset=utf-8");
        when(turtleType.getInputStream()).thenReturn(new ByteArrayInputStream("x".getBytes()));
        when(turtleType.getSubmittedFileName()).thenReturn("x.ttl");
        HttpServletRequest turtleReq = mock(HttpServletRequest.class);
        when(turtleReq.getParts()).thenReturn(List.of(turtleType));
        assertEquals(
                "text/turtle; charset=utf-8",
                support.readParts(turtleReq).get(0).contentType());
    }
}
