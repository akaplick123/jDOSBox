package jdos.misc;

import jdos.debug.Debug;
import jdos.types.LogSeverities;

public class Log {

  static public int level = LogSeverities.LOG_NORMAL;

  static public void log_msg(String msg) {
    System.out.println(msg);
  }

  static public void exit(String msg) {
    System.out.print(msg);
    Debug.close();
    System.exit(0);
  }

  static public void log(int type, int severity, String msg) {
    System.out.println(msg);
  }
}
