package jdos.debug;

import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.event.KeyEvent;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import jdos.Dosbox;
import jdos.misc.Log;
import jdos.misc.LogSeverity;
import jdos.misc.LogType;
import jdos.misc.Msg;
import jdos.misc.setup.Prop_bool;
import jdos.misc.setup.Prop_string;
import jdos.misc.setup.Property;
import jdos.misc.setup.Section;
import jdos.misc.setup.Section_prop;

public class Debug_gui {

  private static final int MAX_LOG_BUFFER = 500;
  private static final int SCREEN_ROWS = 50;
  private static final int SCREEN_COLUMNS = 80;
  private static final int OUTPUT_ROW = 32;
  private static final int OUTPUT_ROWS = SCREEN_ROWS - OUTPUT_ROW;

  static class _LogGroup {

    String front;
    boolean enabled;
  }

  private static final EnumMap<LogType, _LogGroup> loggrp = new EnumMap<>(LogType.class);
  private static final List<String> logBuff = new ArrayList<>();
  private static final char[][] screen = new char[SCREEN_ROWS][SCREEN_COLUMNS];
  private static int logBuffPos;
  private static OutputStream debuglog;
  private static JFrame frame;
  private static volatile JTextPane screenArea;
  private static SimpleAttributeSet barStyle;

  static {
    for (int row = 0; row < SCREEN_ROWS; row++) {
      for (int column = 0; column < SCREEN_COLUMNS; column++) {
        screen[row][column] = ' ';
      }
    }
  }

  static Section.SectionFunction LOG_Destroy = new Section.SectionFunction() {
    public void call(Section section) {
      if (debuglog != null) {
        try {
          debuglog.close();
        } catch (IOException e) {
          e.printStackTrace(System.err);
        } finally {
          debuglog = null;
        }
      }
    }
  };

  static Section.SectionFunction LOG_Init = new Section.SectionFunction() {
    public void call(Section section) {
      Section_prop sect = (Section_prop) section;
      LOG_Destroy.call(section);
      String logfile = sect.Get_string("logfile");
      if (logfile != null && !logfile.isEmpty()) {
        try {
          debuglog = new FileOutputStream(logfile);
        } catch (IOException e) {
          e.printStackTrace(System.err);
        }
      }
      sect.AddDestroyFunction(LOG_Destroy);
      for (LogType logType : LogType.values()) {
        if (logType != LogType.LOG_ALL) {
          loggrp.get(logType).enabled =
              sect.Get_bool(loggrp.get(logType).front.toLowerCase(Locale.ROOT));
        }
      }
    }
  };

  public static void DEBUG_ShowMsg(String format, Object... args) {
    String message = String.format(Locale.ROOT, format, args);
    if (message.length() > 511) {
      message = message.substring(0, 511);
    }
    if (!message.endsWith("\n") && message.length() < 511) {
      message += "\n";
    }

    if (debuglog != null) {
      try {
        debuglog.write(message.getBytes(StandardCharsets.UTF_8));
        debuglog.flush();
      } catch (IOException e) {
        e.printStackTrace(System.err);
      }
    }

    synchronized (logBuff) {
      logBuff.add(message);
      if (logBuff.size() > MAX_LOG_BUFFER) {
        logBuff.remove(0);
      }
      logBuffPos = logBuff.size();
      if (screenArea != null) {
        DEBUG_RefreshPage(0);
      }
    }
  }

  public static void DEBUG_RefreshPage(int scroll) {
    synchronized (logBuff) {
      if (scroll == -1 && logBuffPos > 0) {
        logBuffPos--;
      } else if (scroll == 1 && logBuffPos < logBuff.size()) {
        logBuffPos++;
      } else if (scroll == -OUTPUT_ROWS) {
        logBuffPos = Math.max(0, logBuffPos - OUTPUT_ROWS);
      } else if (scroll == OUTPUT_ROWS) {
        logBuffPos = Math.min(logBuff.size(), logBuffPos + OUTPUT_ROWS);
      } else if (scroll == Integer.MIN_VALUE) {
        logBuffPos = 0;
      } else if (scroll == Integer.MAX_VALUE) {
        logBuffPos = logBuff.size();
      }
      if (SwingUtilities.isEventDispatchThread()) {
        renderScreen();
      } else {
        SwingUtilities.invokeLater(Debug_gui::renderScreen);
      }
    }
  }

  public static void LOG(LogType type, LogSeverity severity, String message, Object... args) {
    _LogGroup group = loggrp.get(type);
    if (group == null || group.front == null) {
      if (args.length > 0) {
        message = String.format(Locale.ROOT, message, args);
      }
      DEBUG_ShowMsg("%s", message);
      return;
    }
    if (severity != LogSeverity.LOG_ERROR && !group.enabled) {
      return;
    }
    if (args.length > 0) {
      message = String.format(Locale.ROOT, message, args);
    }
    DEBUG_ShowMsg("%10d: %s:%s\n",
        Integer.toUnsignedLong(Debug.cycle_count), group.front, message);
  }

  private static void Draw_RegisterLayout() {
    addText(1, 0, "EAX=");
    addText(2, 0, "EBX=");
    addText(3, 0, "ECX=");
    addText(4, 0, "EDX=");

    addText(1, 14, "ESI=");
    addText(2, 14, "EDI=");
    addText(3, 14, "EBP=");
    addText(4, 14, "ESP=");

    addText(1, 28, "DS=");
    addText(1, 38, "ES=");
    addText(1, 48, "FS=");
    addText(1, 58, "GS=");
    addText(1, 68, "SS=");

    addText(2, 28, "CS=");
    addText(2, 38, "EIP=");

    addText(3, 75, "CPL");
    addText(3, 68, "IOPL");
    addText(2, 52, "C  Z  S  O  A  P  D  I  T ");
  }

  private static void DrawBars() {
    addText(0, 0, "-----(Register Overview                   )-----                                ");
    addText(5, 0, "-----(Data Overview   Scroll: page up/down)-----                                ");
    addText(14, 0, "-----(Code Overview   Scroll: up/down     )-----                                ");
    addText(26, 0, "-----(Variable Overview                   )-----                                ");
    addText(31, 0, "-----(Output          Scroll: home/end    )-----                                ");
  }

  private static void MakeSubWindows() {
    DrawBars();
    Draw_RegisterLayout();
    renderScreen();
  }

  private static void MakePairs() {
    barStyle = new SimpleAttributeSet();
    StyleConstants.setForeground(barStyle, Color.BLACK);
    StyleConstants.setBackground(barStyle, Color.CYAN);
  }

  public static void LOG_StartUp() {
    for (LogType logType : LogType.values()) {
      _LogGroup group = new _LogGroup();
      group.enabled = logType == LogType.LOG_ALL;
      loggrp.put(logType, group);
    }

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
    loggrp.get(LogType.LOG_PCI).front = "PCI";
    loggrp.get(LogType.LOG_FLOPPY).front = "FLOPPY";

    Section_prop sect = Dosbox.control.AddSection_prop("log", LOG_Init);
    Prop_string logfile = sect.Add_string("logfile", Property.Changeable.Always, "");
    logfile.Set_help("file where the log messages will be saved to");
    for (LogType logType : LogType.values()) {
      if (logType == LogType.LOG_ALL) {
        continue;
      }
      Prop_bool enabled = sect.Add_bool(loggrp.get(logType).front.toLowerCase(Locale.ROOT),
          Property.Changeable.Always, true);
      enabled.Set_help("Enable/Disable logging of this type.");
    }
    Msg.add("LOG_CONFIGFILE_HELP", "Logging related options for the debugger.\n");
  }

  public static void DBGUI_StartUp() {
    Log.setCallback(Debug_gui::LOG);
    Debug.cycle_count = 0;
    MakePairs();
    MakeSubWindows();

    if (GraphicsEnvironment.isHeadless()) {
      return;
    }
    Runnable createWindow = () -> {
      if (frame == null) {
        frame = new JFrame("DOSBox Debugger");
        screenArea = new JTextPane();
        screenArea.setEditable(false);
        screenArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        bindScrollKey(KeyEvent.VK_UP, -1);
        bindScrollKey(KeyEvent.VK_DOWN, 1);
        bindScrollKey(KeyEvent.VK_PAGE_UP, -OUTPUT_ROWS);
        bindScrollKey(KeyEvent.VK_PAGE_DOWN, OUTPUT_ROWS);
        bindScrollKey(KeyEvent.VK_HOME, Integer.MIN_VALUE);
        bindScrollKey(KeyEvent.VK_END, Integer.MAX_VALUE);
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.setContentPane(new JScrollPane(screenArea));
        frame.setSize(1100, 900);
        frame.setLocationByPlatform(true);
      }
      renderScreen();
      frame.setVisible(true);
    };
    if (SwingUtilities.isEventDispatchThread()) {
      createWindow.run();
    } else {
      SwingUtilities.invokeLater(createWindow);
    }
  }

  public static void DEBUG_SetupConsole() {
    DBGUI_StartUp();
  }

  private static void addText(int row, int column, String text) {
    for (int i = 0; i < text.length() && column + i < SCREEN_COLUMNS; i++) {
      screen[row][column + i] = text.charAt(i);
    }
  }

  private static void renderScreen() {
    if (screenArea == null) {
      return;
    }
    synchronized (logBuff) {
      char[][] displayed = new char[SCREEN_ROWS][SCREEN_COLUMNS];
      for (int row = 0; row < SCREEN_ROWS; row++) {
        System.arraycopy(screen[row], 0, displayed[row], 0, SCREEN_COLUMNS);
      }

      List<String> lines = new ArrayList<>();
      for (int i = 0; i < logBuffPos; i++) {
        String[] messageLines = logBuff.get(i).split("\\n", -1);
        for (int lineIndex = 0; lineIndex < messageLines.length; lineIndex++) {
          String line = messageLines[lineIndex];
          if (lineIndex == messageLines.length - 1 && line.isEmpty()) {
            continue;
          }
          if (line.isEmpty()) {
            lines.add("");
          } else {
            for (int start = 0; start < line.length(); start += SCREEN_COLUMNS) {
              lines.add(line.substring(start, Math.min(start + SCREEN_COLUMNS, line.length())));
            }
          }
        }
      }
      int start = Math.max(0, lines.size() - OUTPUT_ROWS);
      for (int i = start; i < lines.size(); i++) {
        String line = lines.get(i);
        int row = OUTPUT_ROW + i - start;
        for (int column = 0; column < line.length(); column++) {
          displayed[row][column] = line.charAt(column);
        }
      }

      StyledDocument document = screenArea.getStyledDocument();
      try {
        document.remove(0, document.getLength());
        for (int row = 0; row < SCREEN_ROWS; row++) {
          document.insertString(document.getLength(), new String(displayed[row]) + "\n", null);
        }
        if (barStyle != null) {
          applyBarStyle(document, 0);
          applyBarStyle(document, 5);
          applyBarStyle(document, 14);
          applyBarStyle(document, 26);
          applyBarStyle(document, 31);
        }
      } catch (BadLocationException e) {
        throw new IllegalStateException("Unable to render debugger screen", e);
      }
    }
  }

  private static void bindScrollKey(int keyCode, int scroll) {
    String actionName = "scroll-" + keyCode;
    screenArea.getInputMap().put(KeyStroke.getKeyStroke(keyCode, 0), actionName);
    screenArea.getActionMap().put(actionName, new javax.swing.AbstractAction() {
      public void actionPerformed(java.awt.event.ActionEvent event) {
        DEBUG_RefreshPage(scroll);
      }
    });
  }

  private static void applyBarStyle(StyledDocument document, int row) throws BadLocationException {
    int offset = row * (SCREEN_COLUMNS + 1);
    document.setCharacterAttributes(offset, SCREEN_COLUMNS, barStyle, false);
  }
}
