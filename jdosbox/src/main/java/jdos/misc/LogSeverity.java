package jdos.misc;

public enum LogSeverity {
  LOG_NORMAL(0),
  LOG_WARN(1),
  LOG_ERROR(2);

  private final int value;

  LogSeverity(int value) {
    this.value = value;
  }

  boolean isHigherOrEqualTo(LogSeverity o) {
    return value >= o.value;
  }
}
