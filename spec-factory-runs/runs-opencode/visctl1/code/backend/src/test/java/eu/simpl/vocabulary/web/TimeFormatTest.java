package eu.simpl.vocabulary.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class TimeFormatTest {

    @Test
    void nullInstantFormatsToNull() {
        assertThat(TimeFormat.format(null)).isNull();
    }

    @Test
    void formatsUtcToTheSecond() {
        assertThat(TimeFormat.format(Instant.parse("2024-03-01T10:15:30Z")))
                .isEqualTo("2024-03-01T10:15:30Z");
    }

    @Test
    void dropsSubSecondPrecision() {
        // D58: times are returned to the second.
        assertThat(TimeFormat.format(Instant.parse("2024-03-01T10:15:30.999123456Z")))
                .isEqualTo("2024-03-01T10:15:30Z");
    }

    @Test
    void convertsOtherOffsetsToUtc() {
        Instant instant = OffsetDateTime.of(2024, 3, 1, 10, 15, 30, 0, ZoneOffset.ofHours(5)).toInstant();
        assertThat(TimeFormat.format(instant)).isEqualTo("2024-03-01T05:15:30Z");
    }

    @Test
    void padsSingleDigitFields() {
        assertThat(TimeFormat.format(Instant.parse("2024-01-02T03:04:05Z")))
                .isEqualTo("2024-01-02T03:04:05Z");
    }
}
