package jdos.misc;

import jdos.debug.Debug;
import jdos.util.StringHelper;

public class Log {

  static public LogSeverity level = LogSeverity.LOG_NORMAL;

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
      System.out.println(msg);
    }
  }

  public static boolean isEnabled(LogSeverity severity) {
    return severity.isHigherOrEqualTo(level);
  }
}
