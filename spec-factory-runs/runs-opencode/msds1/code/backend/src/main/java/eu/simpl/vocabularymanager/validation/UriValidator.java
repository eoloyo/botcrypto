package eu.simpl.vocabularymanager.validation;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.regex.Pattern;

public final class UriValidator {
  private static final Pattern SCHEME = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:.*$");
  private static final Pattern NAME = Pattern.compile("^[A-Z][a-zA-Z0-9]*$");
  private static final Pattern NAME_FILTER = Pattern.compile("^[A-Za-z0-9]+$");
  private static final Pattern DIGITS = Pattern.compile("^[0-9]+$");

  private UriValidator() {}

  public static boolean isAbsoluteUri(String value) {
    if (value == null || value.isEmpty() || !SCHEME.matcher(value).matches()) {
      return false;
    }
    if (value.chars().anyMatch(c -> c <= 0x20 || c == 0x7f)) {
      return false;
    }
    try {
      URI uri = new URI(value);
      return uri.isAbsolute() && uri.getScheme() != null;
    } catch (URISyntaxException e) {
      return false;
    }
  }

  public static String normalizeKey(String uri) {
    if (uri == null || uri.isEmpty()) {
      return uri;
    }
    char last = uri.charAt(uri.length() - 1);
    if (last == '#' || last == '/') {
      return uri.substring(0, uri.length() - 1);
    }
    return uri;
  }

  public static boolean isValidName(String value) {
    return value != null
        && value.length() >= 3
        && value.length() <= 64
        && NAME.matcher(value).matches();
  }

  public static boolean isValidNameFilter(String value) {
    return value != null
        && value.length() >= 1
        && value.length() <= 64
        && NAME_FILTER.matcher(value).matches();
  }

  public static boolean isDigits(String value) {
    return value != null && !value.isEmpty() && DIGITS.matcher(value).matches();
  }

  public static Integer parsePositiveInt(String value) {
    if (!isDigits(value)) {
      return null;
    }
    try {
      int n = Integer.parseInt(value);
      return n >= 1 ? n : null;
    } catch (NumberFormatException e) {
      return null;
    }
  }
}
