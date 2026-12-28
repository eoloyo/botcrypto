package eu.simpl.vocabularymanager.validation;

public class TurtleSyntaxException extends Exception {
  private final long line;
  private final long column;

  public TurtleSyntaxException(String message, long line, long column) {
    super(message);
    this.line = line;
    this.column = column;
  }

  public long line() {
    return line;
  }

  public long column() {
    return column;
  }
}
