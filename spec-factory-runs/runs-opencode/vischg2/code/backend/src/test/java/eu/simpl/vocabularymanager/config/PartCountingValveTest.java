package eu.simpl.vocabularymanager.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import org.apache.tomcat.util.net.ApplicationBufferHandler;
import org.junit.jupiter.api.Test;

/** The counting tee of PartCountingValve, against a fake connector input buffer. */
class PartCountingValveTest {

    private static final String BOUNDARY = "----teeBoundary";

    /** A handler that keeps the buffer the delegate set, like the container input buffer does. */
    private static final class Handler implements ApplicationBufferHandler {
        private ByteBuffer buffer = ByteBuffer.allocate(0);

        @Override
        public void setByteBuffer(ByteBuffer buffer) {
            this.buffer = buffer;
        }

        @Override
        public ByteBuffer getByteBuffer() {
            return buffer;
        }

        @Override
        public void expand(int size) {}
    }

    /** A delegate that serves the body in fixed-size chunks, like the HTTP input buffer does. */
    private static final class ChunkedDelegate implements org.apache.coyote.InputBuffer {
        private final byte[] body;
        private final int chunk;
        private int offset = 0;

        ChunkedDelegate(byte[] body, int chunk) {
            this.body = body;
            this.chunk = chunk;
        }

        @Override
        public int doRead(ApplicationBufferHandler handler) throws IOException {
            if (offset >= body.length) {
                return -1;
            }
            int length = Math.min(chunk, body.length - offset);
            ByteBuffer view = ByteBuffer.wrap(body, offset, length);
            handler.setByteBuffer(view);
            offset += length;
            return length;
        }

        @Override
        public int available() {
            return body.length - offset;
        }
    }

    private static byte[] body(int parts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts; i++) {
            sb.append("--").append(BOUNDARY).append("\r\n");
            sb.append("Content-Disposition: form-data; name=\"f\"\r\n\r\n");
            sb.append("value").append(i).append("\r\n");
        }
        sb.append("--").append(BOUNDARY).append("--\r\n");
        return sb.toString().getBytes(StandardCharsets.ISO_8859_1);
    }

    private static int drain(org.apache.coyote.InputBuffer buffer, Handler handler) throws IOException {
        int total = 0;
        while (true) {
            int read = buffer.doRead(handler);
            if (read < 0) {
                return total;
            }
            total += read;
        }
    }

    @Test
    void theTeeCountsThePartsThatFlowThrough() throws IOException {
        byte[] body = body(65);
        PartCounter counter = new PartCounter(BOUNDARY);
        Handler handler = new Handler();
        org.apache.coyote.InputBuffer tee =
                new PartCountingValve.CountingInputBuffer(new ChunkedDelegate(body, 8192), counter);
        assertEquals(body.length, drain(tee, handler));
        assertEquals(65, counter.count());
    }

    @Test
    void theTeeCountsAcrossSmallChunks() throws IOException {
        byte[] body = body(70);
        PartCounter counter = new PartCounter(BOUNDARY);
        Handler handler = new Handler();
        org.apache.coyote.InputBuffer tee =
                new PartCountingValve.CountingInputBuffer(new ChunkedDelegate(body, 5), counter);
        assertEquals(body.length, drain(tee, handler));
        assertEquals(70, counter.count());
    }

    @Test
    void theTeeDelegatesAvailable() {
        byte[] body = body(3);
        ChunkedDelegate delegate = new ChunkedDelegate(body, 2);
        PartCountingValve.CountingInputBuffer tee =
                new PartCountingValve.CountingInputBuffer(delegate, new PartCounter(BOUNDARY));
        assertEquals(body.length, tee.available());
    }
}
