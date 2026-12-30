package eu.simpl.vocabularymanager.config;

import jakarta.servlet.ServletException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Locale;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.ValveBase;
import org.apache.tomcat.util.net.ApplicationBufferHandler;

/**
 * Counts the parts of a multipart request in the byte stream itself (D215). The container drops
 * a part with an empty name before getParts() reports it (D121), so the service cannot see every
 * part through getParts() alone. The valve wraps the connector input buffer with a counting tee:
 * the container still parses every name and value (D121 forbids an own multipart parser), and
 * the tee only counts the boundary delimiters as the bytes flow through. The count travels as a
 * request attribute that ApiSupport.readMultipart reads after getParts().
 */
public class PartCountingValve extends ValveBase {

    public static final String COUNTER_ATTRIBUTE = PartCountingValve.class.getName() + ".counter";

    @Override
    public void invoke(Request request, Response response) throws IOException, ServletException {
        String contentType = request.getContentType();
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("multipart/form-data")) {
            String boundary = boundaryOf(contentType);
            org.apache.coyote.Request coyote = request.getCoyoteRequest();
            org.apache.coyote.InputBuffer original = coyote == null ? null : coyote.getInputBuffer();
            if (boundary != null && original != null) {
                PartCounter counter = new PartCounter(boundary);
                coyote.setInputBuffer(new CountingInputBuffer(original, counter));
                request.setAttribute(COUNTER_ATTRIBUTE, counter);
                try {
                    getNext().invoke(request, response);
                } finally {
                    coyote.setInputBuffer(original);
                    request.removeAttribute(COUNTER_ATTRIBUTE);
                }
                return;
            }
        }
        getNext().invoke(request, response);
    }

    /** The boundary parameter of the Content-Type header, without the optional quotes. */
    static String boundaryOf(String contentType) {
        for (String element : contentType.split(";")) {
            String part = element.trim();
            if (part.toLowerCase(Locale.ROOT).startsWith("boundary=")) {
                String value = part.substring("boundary=".length()).trim();
                if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                    value = value.substring(1, value.length() - 1);
                }
                return value.isEmpty() ? null : value;
            }
        }
        return null;
    }

    /** The tee: delegates every read and counts the delimiters in the bytes that pass through. */
    static final class CountingInputBuffer implements org.apache.coyote.InputBuffer {

        private final org.apache.coyote.InputBuffer delegate;
        private final PartCounter counter;

        CountingInputBuffer(org.apache.coyote.InputBuffer delegate, PartCounter counter) {
            this.delegate = delegate;
            this.counter = counter;
        }

        @Override
        public int doRead(ApplicationBufferHandler handler) throws IOException {
            int read = delegate.doRead(handler);
            if (read > 0) {
                ByteBuffer buffer = handler.getByteBuffer();
                if (buffer != null) {
                    ByteBuffer view = buffer.duplicate();
                    view.limit(view.position() + Math.min(read, view.remaining()));
                    byte[] chunk = new byte[view.remaining()];
                    view.get(chunk);
                    counter.feed(chunk, 0, chunk.length);
                }
            }
            return read;
        }

        @Override
        public int available() {
            return delegate.available();
        }
    }
}
