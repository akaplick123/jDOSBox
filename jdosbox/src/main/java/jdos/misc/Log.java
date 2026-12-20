package jdos.misc;

import jdos.debug.Debug;
import jdos.util.StringHelper;

public class Log {

  public interface LogCallback {

    void log(LogType type, LogSeverity severity, String message);
  }

  private static final LogCallback SYSTEM_OUT_CALLBACK =
      (type, severity, message) -> System.out.println(message);
  private static volatile LogCallback callback = SYSTEM_OUT_CALLBACK;

  static public LogSeverity level = LogSeverity.LOG_NORMAL;

  public static void setCallback(LogCallback logCallback) {
    if (logCallback == null) {
      throw new IllegalArgumentException("Log callback cannot be null");
    }
    callback = logCallback;
  }

  public static void resetCallback() {
    callback = SYSTEM_OUT_CALLBACK;
  }

  static public void log_msgf(String msgFormat, Object... args) {
    log_msg(StringHelper.sprintf(msgFormat, args));
  }

  static public void log_msg(String msg) {
    System.out.println(msg);
  }

  static public void exit(String msg) {
    System.out.print(msg);
    Debug.close();
    System.exit(0);
  }

  static public void log(LogType type, LogSeverity severity, String msg) {
    if (isEnabled(severity)) {
      callback.log(type, severity, msg);
    }
  }

  public static boolean isEnabled(LogSeverity severity) {
    return severity.isHigherOrEqualTo(level);
  }
}
