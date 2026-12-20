package jdos.misc;

import jdos.Dosbox;
import jdos.debug.Debug;

public class Log {

  static public final int level = 1;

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
