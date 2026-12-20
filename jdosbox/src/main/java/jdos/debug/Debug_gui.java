package jdos.debug;

import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.EnumMap;
import jdos.Dosbox;
import jdos.misc.Msg;
import jdos.misc.setup.Prop_bool;
import jdos.misc.setup.Prop_string;
import jdos.misc.setup.Property;
import jdos.misc.setup.Section;
import jdos.misc.setup.Section_prop;
import jdos.misc.LogType;

public class Debug_gui {

  static class _LogGroup {

    String front;
    boolean enabled;
  }

  static EnumMap<LogType, _LogGroup> loggrp = new EnumMap<>(LogType.class);
  static OutputStream debuglog;

  static Section.SectionFunction LOG_Destroy = new Section.SectionFunction() {
    public void call(Section section) {
      if (debuglog != null) {
        try {
          debuglog.close();
        } catch (Exception ignored) {
        }
      }
    }
  };
  static Section.SectionFunction LOG_Init = new Section.SectionFunction() {
    public void call(Section section) {
      Section_prop sect = (Section_prop) section;
      String blah = sect.Get_string("logfile");
      if (blah != null && !blah.isEmpty()) {
        try {
          debuglog = new FileOutputStream(blah);
        } catch (Exception e) {
          e.printStackTrace(System.err);
        }
      }
      sect.AddDestroyFunction(LOG_Destroy);
      for (LogType logType : LogType.values()) {
        loggrp.get(logType).enabled = sect.Get_bool(loggrp.get(logType).front.toLowerCase());
      }
    }
  };

  public static void LOG_StartUp() {
    for (LogType logType : LogType.values()) {
      loggrp.put(logType, new _LogGroup());
    }
    /* Setup logging groups */
    loggrp.get(LogType.LOG_ALL).front = "ALL";
    loggrp.get(LogType.LOG_VGA).front = "VGA";
    loggrp.get(LogType.LOG_VGAGFX).front = "VGAGFX";
    loggrp.get(LogType.LOG_VGAMISC).front = "VGAMISC";
    loggrp.get(LogType.LOG_INT10).front = "INT10";
    loggrp.get(LogType.LOG_SB).front = "SBLASTER";
    loggrp.get(LogType.LOG_DMACONTROL).front = "DMA_CONTROL";

    loggrp.get(LogType.LOG_FPU).front = "FPU";
    loggrp.get(LogType.LOG_CPU).front = "CPU";
    loggrp.get(LogType.LOG_PAGING).front = "PAGING";

    loggrp.get(LogType.LOG_FCB).front = "FCB";
    loggrp.get(LogType.LOG_FILES).front = "FILES";
    loggrp.get(LogType.LOG_IOCTL).front = "IOCTL";
    loggrp.get(LogType.LOG_EXEC).front = "EXEC";
    loggrp.get(LogType.LOG_DOSMISC).front = "DOSMISC";

    loggrp.get(LogType.LOG_PIT).front = "PIT";
    loggrp.get(LogType.LOG_KEYBOARD).front = "KEYBOARD";
    loggrp.get(LogType.LOG_PIC).front = "PIC";

    loggrp.get(LogType.LOG_MOUSE).front = "MOUSE";
    loggrp.get(LogType.LOG_BIOS).front = "BIOS";
    loggrp.get(LogType.LOG_GUI).front = "GUI";
    loggrp.get(LogType.LOG_MISC).front = "MISC";

    loggrp.get(LogType.LOG_IO).front = "IO";

    /* Register the log section */
    Section_prop sect = Dosbox.control.AddSection_prop("log", LOG_Init);
    Prop_string Pstring = sect.Add_string("logfile", Property.Changeable.Always, "");
    Pstring.Set_help("file where the log messages will be saved to");
    for (LogType logType : LogType.values()) {
      if (logType == LogType.LOG_ALL) {
        continue;
      }
      Prop_bool Pbool = sect.Add_bool(loggrp.get(logType).front.toLowerCase(),
          Property.Changeable.Always, true);
      Pbool.Set_help("Enable/Disable logging of this type.");
    }
    Msg.add("LOG_CONFIGFILE_HELP", "Logging related options for the debugger.\n");
  }
}
