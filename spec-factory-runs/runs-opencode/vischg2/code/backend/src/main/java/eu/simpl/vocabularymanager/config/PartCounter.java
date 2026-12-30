package eu.simpl.vocabularymanager.config;

import java.nio.charset.StandardCharsets;

/**
 * Counts the parts of a multipart request body in the byte stream itself (D215). The container
 * drops a part with an empty name before getParts() reports it (D121), so the service cannot see
 * every part through getParts() alone. D215 allows the build to count the parts in the request
 * itself; the reading of names and values stays with the container parser.
 *
 * <p>The counting mirrors the boundary rules of the container parser: the first delimiter is
 * '--' plus the boundary anywhere in the preamble, every later delimiter is CRLF plus '--' plus
 * the boundary, a delimiter followed by CRLF (or a lone LF) starts a part, a delimiter followed
 * by '--' closes the request, and nothing after the closing delimiter counts.
 */
public final class PartCounter {

    private static final byte CR = '\r';
    private static final byte LF = '\n';
    private static final byte DASH = '-';

    private final byte[] firstDelimiter;
    private final byte[] nextDelimiter;
    private final int[] firstFailure;
    private final int[] nextFailure;

    /** 0 preamble, 1 body, 2 closed, 3 malformed. Counting stops at 2 and 3. */
    private int phase = 0;

    private int matched = 0;
    private boolean markerPending = false;
    private int markerByte = -1;
    private int count = 0;

    public PartCounter(String boundary) {
        if (boundary == null || boundary.isEmpty()) {
            throw new IllegalArgumentException("boundary must not be empty");
        }
        byte[] value = boundary.getBytes(StandardCharsets.ISO_8859_1);
        firstDelimiter = new byte[value.length + 2];
        firstDelimiter[0] = DASH;
        firstDelimiter[1] = DASH;
        System.arraycopy(value, 0, firstDelimiter, 2, value.length);
        nextDelimiter = new byte[value.length + 4];
        nextDelimiter[0] = CR;
        nextDelimiter[1] = LF;
        nextDelimiter[2] = DASH;
        nextDelimiter[3] = DASH;
        System.arraycopy(value, 0, nextDelimiter, 4, value.length);
        firstFailure = failureTable(firstDelimiter);
        nextFailure = failureTable(nextDelimiter);
    }

    /** Feeds a chunk of the request body. Chunks may split a delimiter anywhere. */
    public void feed(byte[] buffer, int offset, int length) {
        for (int i = offset; i < offset + length; i++) {
            feed(buffer[i]);
        }
    }

    /** The parts counted so far. Complete once the closing delimiter has passed through. */
    public int count() {
        return count;
    }

    private void feed(byte b) {
        if (phase >= 2) {
            return;
        }
        if (markerPending) {
            feedMarker(b);
            return;
        }
        byte[] pattern = phase == 0 ? firstDelimiter : nextDelimiter;
        int[] failure = phase == 0 ? firstFailure : nextFailure;
        while (matched > 0 && b != pattern[matched]) {
            matched = failure[matched - 1];
        }
        if (b == pattern[matched]) {
            matched++;
            if (matched == pattern.length) {
                matched = 0;
                markerPending = true;
                markerByte = -1;
            }
        }
    }

    /** The one or two bytes after a delimiter decide whether it starts a part or closes the request. */
    private void feedMarker(byte b) {
        markerPending = false;
        if (markerByte < 0) {
            if (b == LF) {
                // The container parser accepts a lone LF as the marker (its IE5 Mac workaround).
                partStarted();
            } else if (b == CR || b == DASH) {
                markerByte = b;
                markerPending = true;
            } else {
                phase = 3;
            }
            return;
        }
        int first = markerByte;
        markerByte = -1;
        if (first == CR) {
            if (b == LF) {
                partStarted();
            } else {
                phase = 3;
            }
        } else {
            if (b == DASH) {
                phase = 2;
            } else {
                phase = 3;
            }
        }
    }

    private void partStarted() {
        count++;
        phase = 1;
        matched = 0;
        markerPending = false;
        markerByte = -1;
    }

    /** The KMP failure table of a pattern. */
    private static int[] failureTable(byte[] pattern) {
        int[] failure = new int[pattern.length];
        int matched = 0;
        for (int i = 1; i < pattern.length; i++) {
            while (matched > 0 && pattern[i] != pattern[matched]) {
                matched = failure[matched - 1];
            }
            if (pattern[i] == pattern[matched]) {
                matched++;
            }
            failure[i] = matched;
        }
        return failure;
    }
}
