package eu.simpl.vocabularymanager.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class PartCounterTest {

    private static final String BOUNDARY = "----testBoundary7MA4YWxkTrZu0gW";

    /** A well-formed multipart body with the given part contents, plus an epilogue. */
    private static byte[] body(String... contents) {
        StringBuilder sb = new StringBuilder();
        for (String content : contents) {
            sb.append("--").append(BOUNDARY).append("\r\n");
            sb.append("Content-Disposition: form-data; name=\"field\"\r\n\r\n");
            sb.append(content).append("\r\n");
        }
        sb.append("--").append(BOUNDARY).append("--\r\n");
        sb.append("epilogue that must not count\r\n");
        return sb.toString().getBytes(StandardCharsets.ISO_8859_1);
    }

    private static PartCounter counterFor(byte[] body, int chunkSize) {
        PartCounter counter = new PartCounter(BOUNDARY);
        for (int offset = 0; offset < body.length; offset += chunkSize) {
            int length = Math.min(chunkSize, body.length - offset);
            counter.feed(body, offset, length);
        }
        return counter;
    }

    @Test
    void countsEveryPartAlsoWithEmptyNames() {
        // D215: the counter sees the delimiters, so a part with an empty name counts too.
        String[] contents = new String[65];
        for (int i = 0; i < 65; i++) {
            contents[i] = i % 2 == 0 ? "value" + i : "";
        }
        assertEquals(65, counterFor(body(contents), 8192).count());
    }

    @Test
    void countsExactly64Parts() {
        String[] contents = new String[64];
        for (int i = 0; i < 64; i++) {
            contents[i] = "value" + i;
        }
        assertEquals(64, counterFor(body(contents), 8192).count());
    }

    @Test
    void countsTheSameWhenTheChunksSplitDelimiters() {
        String[] contents = new String[70];
        for (int i = 0; i < 70; i++) {
            contents[i] = "value" + i;
        }
        byte[] body = body(contents);
        assertEquals(70, counterFor(body, 1).count());
        assertEquals(70, counterFor(body, 3).count());
        assertEquals(70, counterFor(body, 7).count());
        assertEquals(70, counterFor(body, body.length).count());
    }

    @Test
    void ignoresThePreambleAndTheEpilogue() {
        String withPreamble = "preamble text\r\n" + new String(body("a", "b"), StandardCharsets.ISO_8859_1);
        assertEquals(
                2,
                counterFor(withPreamble.getBytes(StandardCharsets.ISO_8859_1), 5)
                        .count());
    }

    @Test
    void doesNotCountADelimiterThatIsNotAtALineStart() {
        // In the body the container searches for CRLF plus the delimiter, so a boundary-like
        // text inside the content away from a line start is not a part.
        String content = "text --" + BOUNDARY + " more text";
        assertEquals(1, counterFor(body(content), 4).count());
    }

    @Test
    void acceptsALoneLfAsTheMarkerLikeTheContainerParser() {
        String body = "--" + BOUNDARY + "\nContent-Disposition: form-data; name=\"a\"\n\nvalue\n--" + BOUNDARY + "--\n";
        assertEquals(
                1, counterFor(body.getBytes(StandardCharsets.ISO_8859_1), 6).count());
    }

    @Test
    void stopsCountingAtAMalformedMarker() {
        String body = "--" + BOUNDARY + "\r\n\r\nvalue\r\n--" + BOUNDARY + "x\r\n--" + BOUNDARY + "\r\n\r\ny\r\n--"
                + BOUNDARY + "--\r\n";
        assertEquals(
                1, counterFor(body.getBytes(StandardCharsets.ISO_8859_1), 3).count());
    }

    @Test
    void countsNothingWhenTheFirstDelimiterClosesAtOnce() {
        String body = "--" + BOUNDARY + "--\r\n";
        assertEquals(
                0, counterFor(body.getBytes(StandardCharsets.ISO_8859_1), 2).count());
    }

    @Test
    void boundaryOfReadsTheContentTypeParameter() {
        assertEquals("abc", PartCountingValve.boundaryOf("multipart/form-data; boundary=abc"));
        assertEquals("abc", PartCountingValve.boundaryOf("multipart/form-data; boundary=\"abc\""));
        assertEquals("abc", PartCountingValve.boundaryOf("Multipart/Form-Data; BOUNDARY=abc; charset=utf-8"));
        assertNull(PartCountingValve.boundaryOf("multipart/form-data"));
        assertNull(PartCountingValve.boundaryOf("multipart/form-data; boundary="));
    }
}
