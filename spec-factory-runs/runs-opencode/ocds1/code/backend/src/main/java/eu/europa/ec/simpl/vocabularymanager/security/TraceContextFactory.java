package eu.europa.ec.simpl.vocabularymanager.security;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class TraceContextFactory {
    private static final Pattern TRACEPARENT = Pattern.compile("^[0-9a-f]{2}-[0-9a-f]{32}-[0-9a-f]{16}-[0-9a-f]{2}$");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final HexFormat HEX = HexFormat.of();

    public TraceContext create(String traceparentHeader, String correlationHeader) {
        String correlation = correlationHeader == null || correlationHeader.isBlank()
                ? UUID.randomUUID().toString()
                : correlationHeader.trim();
        String traceparent;
        String traceId;
        if (traceparentHeader != null && isValidTraceparent(traceparentHeader.trim())) {
            traceparent = traceparentHeader.trim().toLowerCase();
            traceId = traceparent.substring(3, 35);
        } else {
            traceId = randomHex(16);
            String spanId = randomHex(8);
            traceparent = "00-" + traceId + "-" + spanId + "-01";
        }
        return new TraceContext(traceId, correlation, traceparent);
    }

    public boolean isValidTraceparent(String value) {
        if (!TRACEPARENT.matcher(value).matches()) return false;
        String version = value.substring(0, 2);
        if (version.equals("ff")) return false;
        String traceId = value.substring(3, 35);
        String spanId = value.substring(36, 52);
        if (traceId.equals("00000000000000000000000000000000")) return false;
        if (spanId.equals("0000000000000000")) return false;
        return true;
    }

    private String randomHex(int bytes) {
        byte[] data = new byte[bytes];
        RANDOM.nextBytes(data);
        return HEX.formatHex(data);
    }
}
