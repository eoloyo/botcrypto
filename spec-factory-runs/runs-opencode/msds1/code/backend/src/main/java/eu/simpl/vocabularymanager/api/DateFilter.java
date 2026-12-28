package eu.simpl.vocabularymanager.api;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record DateFilter(String datePrefix, String exactInstant) {
  private static final Pattern PATTERN = Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})(?:T(.+))?$");

  public static DateFilter parse(String parameterName, String value) {
    Matcher matcher = PATTERN.matcher(value);
    if (!matcher.matches()) {
      throw invalid(parameterName, value);
    }
    int year = Integer.parseInt(matcher.group(1));
    int month = Integer.parseInt(matcher.group(2));
    int day = Integer.parseInt(matcher.group(3));
    LocalDate date;
    try {
      date = LocalDate.of(year, month, day);
    } catch (DateTimeException e) {
      throw invalid(parameterName, value);
    }
    if (matcher.group(4) == null) {
      return new DateFilter(date.toString(), null);
    }
    Instant instant;
    try {
      OffsetDateTime odt = OffsetDateTime.parse(value, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
      if (Math.abs(odt.getOffset().getTotalSeconds()) > 18 * 3600) {
        throw invalid(parameterName, value);
      }
      instant = odt.toInstant();
    } catch (DateTimeException e) {
      try {
        LocalDateTime ldt = LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        instant = ldt.toInstant(ZoneOffset.UTC);
      } catch (DateTimeException e2) {
        throw invalid(parameterName, value);
      }
    }
    String exact = DateTimeFormatter.ISO_INSTANT.format(instant.truncatedTo(ChronoUnit.SECONDS));
    return new DateFilter(null, exact);
  }

  private static ProblemException invalid(String name, String value) {
    return ProblemFactory.inputValidation(
        List.of(
            ProblemFactory.schemaIssue(
                "query",
                name,
                "Query parameter '" + name + "' is not a valid date or date-time.")));
  }
}
