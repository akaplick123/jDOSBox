package jdos.debug;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDesktopPane;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JInternalFrame;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToolBar;
import javax.swing.DefaultListModel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import jdos.Dosbox;
import jdos.cpu.CPU;
import jdos.cpu.CPU_Regs;
import jdos.hardware.Memory;
import jdos.hardware.RAM;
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
  private static final int REGISTERS_PANEL = 0;
  private static final int DATA_PANEL = 1;
  private static final int CODE_PANEL = 2;
  private static final int VARIABLES_PANEL = 3;
  private static final int OUTPUT_PANEL = 4;

  private enum MemoryView {
    DATA,
    CODE,
    STACK,
    ES_DI,
    DS_DX,
    ES_BX,
    CUSTOM
  }

  static class _LogGroup {

    String front;
    boolean enabled;
  }

  private static final EnumMap<LogType, _LogGroup> loggrp = new EnumMap<>(LogType.class);
  private static final List<String> logBuff = new ArrayList<>();
  private static final char[][] screen = new char[SCREEN_ROWS][SCREEN_COLUMNS];
  private static int logBuffPos;
  private static OutputStream debuglog;
  private static volatile JFrame frame;
  private static volatile JTextArea[] panelAreas;
  private static JDesktopPane desktopPane;
  private static JButton pauseButton;
  private static JButton runButton;
  private static JButton stepButton;
  private static volatile int displayedCodeAddress;
  private static MemoryView memoryView = MemoryView.DATA;
  private static int memorySnapshotAddress;
  private static int memorySnapshotSegment;
  private static int memorySnapshotOffset;
  private static int customMemorySegment;
  private static int customMemoryOffset;
  private static int memoryOffsetDelta;
  private static Color debugBackground;
  private static Color debugForeground;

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
      System.out.print("LOG: " + message);
      if (logBuff.size() > MAX_LOG_BUFFER) {
        logBuff.removeFirst();
      }
      logBuffPos = logBuff.size();
      if (panelAreas != null) {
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
        renderOutput();
      } else {
        SwingUtilities.invokeLater(Debug_gui::renderOutput);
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

  public static void DEBUG_DrawScreen() {
    if (panelAreas == null || !Debug.DEBUG_IsPaused()) {
      return;
    }

    synchronized (logBuff) {
      addText(1, 4, hex(CPU_Regs.reg_eax.dword, 8));
      addText(2, 4, hex(CPU_Regs.reg_ebx.dword, 8));
      addText(3, 4, hex(CPU_Regs.reg_ecx.dword, 8));
      addText(4, 4, hex(CPU_Regs.reg_edx.dword, 8));
      addText(1, 18, hex(CPU_Regs.reg_esi.dword, 8));
      addText(2, 18, hex(CPU_Regs.reg_edi.dword, 8));
      addText(3, 18, hex(CPU_Regs.reg_ebp.dword, 8));
      addText(4, 18, hex(CPU_Regs.reg_esp.dword, 8));

      addText(1, 31, hex(CPU_Regs.reg_dsVal.dword, 4));
      addText(1, 41, hex(CPU_Regs.reg_esVal.dword, 4));
      addText(1, 51, hex(CPU_Regs.reg_fsVal.dword, 4));
      addText(1, 61, hex(CPU_Regs.reg_gsVal.dword, 4));
      addText(1, 71, hex(CPU_Regs.reg_ssVal.dword, 4));
      addText(2, 31, hex(CPU_Regs.reg_csVal.dword, 4));
      addText(2, 42, hex(CPU_Regs.reg_eip, 8));

      int[] flagMasks = {CPU_Regs.CF, CPU_Regs.ZF, CPU_Regs.SF, CPU_Regs.OF, CPU_Regs.AF,
          CPU_Regs.PF, CPU_Regs.DF, CPU_Regs.IF, CPU_Regs.TF};
      for (int i = 0; i < flagMasks.length; i++) {
        addText(2, 53 + i * 3, (CPU_Regs.flags & flagMasks[i]) == 0 ? "0" : "1");
      }
      addText(3, 72, Integer.toHexString((CPU_Regs.flags & CPU_Regs.IOPL) >>> 12));
      addText(4, 60, Integer.toUnsignedString(Debug.cycle_count));
      clearRow(27);
      addText(27, 0, "No debugger variables are registered.");

      drawCode();
      drawData();
    }
    renderScreen();
  }

  private static void drawCode() {
    displayedCodeAddress = CPU_Regs.reg_csPhys.dword + CPU_Regs.reg_eip;
    int currentOffset = CPU_Regs.reg_eip;
    int row = 15;
    for (int line = 0; line < 12 && row < 26; line++, row++) {
      clearRow(row);

      int address = CPU_Regs.reg_csPhys.dword + currentOffset;
      int[] bytes = new int[16];
      for (int i = 0; i < bytes.length; i++) {
        try {
          bytes[i] = Memory.mem_readb(address + i) & 0xFF;
        } catch (RuntimeException e) {
          bytes[i] = -1;
        }
      }

      int length = CpuDisassembler.getInstructionLength(bytes);
      length = Math.max(1, Math.min(length, bytes.length));
      String disassembly = CpuDisassembler.disassemble(
          currentOffset, bytes, CPU_Regs.flags, false);
      disassembly = disassembly.replaceAll("\\s+", " ").trim();
      if (disassembly.length() > 27) {
        disassembly = disassembly.substring(0, 27);
      }

      StringBuilder byteText = new StringBuilder();
      for (int i = 0; i < length; i++) {
        if (bytes[i] < 0) {
          byteText.append("?? ");
        } else {
          byteText.append(String.format(Locale.ROOT, "%02X ", bytes[i]));
        }
      }

      String prefix = Debug.DEBUG_HasBreakpoint(
          CPU_Regs.reg_csVal.dword & 0xFFFF, currentOffset, address)
          ? "*"
          : line == 0 ? ">" : " ";
      String text = String.format(Locale.ROOT, "%s%04X:%08X  %-18s %-27s",
          prefix,
          CPU_Regs.reg_csVal.dword & 0xFFFF,
          currentOffset,
          byteText.toString().trim(),
          disassembly);
      addText(row, 0, text);

      if (CpuDisassembler.stopsSequentialDisassembly(bytes)) {
        break;
      }
      currentOffset = (currentOffset + length) & 0xFFFFFFFF;
    }
  }

  private static void drawData() {
    int start = switch (memoryView) {
      case CODE, STACK, ES_DI, DS_DX, ES_BX, CUSTOM, DATA ->
          memorySnapshotAddress;
    };
    start += memoryOffsetDelta;
    for (int line = 0; line < 8; line++) {
      int row = 6 + line;
      clearRow(row);
      StringBuilder text = new StringBuilder();
      if (memoryView == MemoryView.CODE) {
        text.append(String.format(Locale.ROOT, "%04X:%04X  ",
            memorySnapshotSegment, memorySnapshotOffset + memoryOffsetDelta + line * 16));
      } else {
        text.append(String.format(Locale.ROOT, "%08X  ", start + line * 16));
      }
      StringBuilder chars = new StringBuilder();
      for (int i = 0; i < 16; i++) {
        String value = readByte(start + line * 16 + i);
        text.append(value).append(' ');
        int byteValue = "??".equals(value) ? 0 : Integer.parseInt(value, 16);
        chars.append(byteValue >= 32 && byteValue < 127 ? (char) byteValue : '.');
      }
      addText(row, 0, text.append("| ").append(chars).toString());
    }
  }

  private static String readByte(int address) {
    if (RAM.direct == null) {
      return "??";
    }
    try {
      return String.format(Locale.ROOT, "%02X", Memory.mem_readb(address) & 0xFF);
    } catch (IndexOutOfBoundsException e) {
      return "??";
    }
  }

  private static int resolveMemoryAddress(int segment, int offset) {
    if (segment == (CPU_Regs.reg_csVal.dword & 0xFFFF)) {
      return CPU_Regs.reg_csPhys.dword + offset;
    }
    if (CPU.cpu != null && CPU.cpu.pmode && (CPU_Regs.flags & CPU_Regs.VM) == 0) {
      CPU.Descriptor descriptor = new CPU.Descriptor();
      if (CPU.cpu.gdt.GetDescriptor(segment, descriptor)) {
        return descriptor.GetBase() + offset;
      }
    }
    return (segment << 4) + offset;
  }

  private static int getMemoryRegisterOffset(int value) {
    if (CPU.cpu != null && CPU.cpu.pmode && (CPU_Regs.flags & CPU_Regs.VM) == 0) {
      return value;
    }
    return value & 0xFFFF;
  }

  private static String hex(int value, int width) {
    String formatExpression = "%0" + width + "X";
    return String.format(Locale.ROOT, formatExpression, value);
  }

  private static void clearRow(int row) {
    for (int column = 0; column < SCREEN_COLUMNS; column++) {
      screen[row][column] = ' ';
    }
  }

  private static void MakeSubWindows() {
    Draw_RegisterLayout();
  }

  private static void MakePairs() {
    debugBackground = new Color(30, 34, 42);
    debugForeground = new Color(220, 225, 232);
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
    Debug.cycle_count = 0;
    int siOffset = getMemoryRegisterOffset(CPU_Regs.reg_esi.dword);
    memorySnapshotAddress = setMemorySnapshot(
        CPU_Regs.reg_dsVal.dword, siOffset, CPU_Regs.reg_dsPhys.dword);
    MakePairs();
    MakeSubWindows();

    if (GraphicsEnvironment.isHeadless()) {
      return;
    }
    Log.setCallback(Debug_gui::LOG);
    Runnable createWindow = () -> {
      if (frame == null) {
        frame = new JFrame("DOSBox Debugger");
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        JToolBar controls = new JToolBar();
        controls.setFloatable(false);
        pauseButton = new JButton("Pause");
        pauseButton.addActionListener(event -> {
          Debug.DEBUG_Pause();
          updateDebuggerControls();
        });
        runButton = new JButton("Run");
        runButton.addActionListener(event -> {
          Debug.DEBUG_Resume();
          updateDebuggerControls();
        });
        stepButton = new JButton("Step");
        stepButton.addActionListener(event -> {
          Debug.DEBUG_Step();
          updateDebuggerControls();
        });
        JButton breakpointButton = new JButton("Breakpoints...");
        breakpointButton.addActionListener(event -> showBreakpointsDialog());
        JButton cpuLogButton = new JButton("CPU Log...");
        cpuLogButton.addActionListener(event -> showCpuLogDialog());
        controls.add(pauseButton);
        controls.add(runButton);
        controls.add(stepButton);
        controls.add(breakpointButton);
        controls.add(cpuLogButton);
        frame.add(controls, BorderLayout.NORTH);

        desktopPane = new JDesktopPane();
        desktopPane.setBackground(new Color(38, 42, 50));
        panelAreas = new JTextArea[5];
        panelAreas[REGISTERS_PANEL] =
            createPanel("Registers", 0, 0, 950, 145, "Pause DOSBox to inspect registers.");
        panelAreas[VARIABLES_PANEL] =
            createPanel("Variables", 950, 0, 280, 145, "No debugger variables.");
        panelAreas[DATA_PANEL] =
            createMemoryPanel(0, 145, 650, 270, "Pause DOSBox to inspect memory.");
        panelAreas[CODE_PANEL] =
            createPanel("Code bytes", 650, 145, 580, 270, "Pause DOSBox to inspect code.");
        panelAreas[OUTPUT_PANEL] =
            createPanel("Log output", 0, 425, 1230, 400, "Log output appears while paused.");
        bindScrollKey(KeyEvent.VK_UP, -1);
        bindScrollKey(KeyEvent.VK_DOWN, 1);
        bindScrollKey(KeyEvent.VK_PAGE_UP, -OUTPUT_ROWS);
        bindScrollKey(KeyEvent.VK_PAGE_DOWN, OUTPUT_ROWS);
        bindScrollKey(KeyEvent.VK_HOME, Integer.MIN_VALUE);
        bindScrollKey(KeyEvent.VK_END, Integer.MAX_VALUE);
        frame.add(desktopPane, BorderLayout.CENTER);
        frame.addWindowListener(new WindowAdapter() {
          public void windowClosed(WindowEvent event) {
            frame = null;
            panelAreas = null;
            desktopPane = null;
            pauseButton = null;
            runButton = null;
            stepButton = null;
            CpuLog.getInstance().stop();
            Log.resetCallback();
            Debug.DEBUG_Resume();
          }
        });
        frame.setSize(1270, 900);
        frame.setLocationByPlatform(true);
      }
      updateDebuggerControls();
      DEBUG_RefreshScreen();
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

  private static JTextArea createPanel(String title, int x, int y, int width, int height,
      String initialText) {
    JTextArea area = createTextArea(initialText);
    JInternalFrame internalFrame = new JInternalFrame(title, true, true, true, true);
    internalFrame.setContentPane(new JScrollPane(area));
    internalFrame.setBounds(x, y, width, height);
    internalFrame.setVisible(true);
    desktopPane.add(internalFrame);
    return area;
  }

  private static JTextArea createMemoryPanel(int x, int y, int width, int height,
      String initialText) {
    JTextArea area = createTextArea(initialText);
    JToolBar quickJumps = new JToolBar();
    quickJumps.setFloatable(false);
    JButton codeButton = new JButton("CS:EIP");
    codeButton.setToolTipText("Show memory at code pointer");
    codeButton.addActionListener(event -> setMemoryView(MemoryView.CODE));
    JButton stackButton = new JButton("SS:SP");
    stackButton.setToolTipText("Show memory at stack pointer");
    stackButton.addActionListener(event -> setMemoryView(MemoryView.STACK));
    JButton dataButton = new JButton("DS:SI");
    dataButton.setToolTipText("Show memory at source index");
    dataButton.addActionListener(event -> setMemoryView(MemoryView.DATA));
    JButton extraDataButton = new JButton("ES:DI");
    extraDataButton.setToolTipText("Show memory at destination index");
    extraDataButton.addActionListener(event -> setMemoryView(MemoryView.ES_DI));
    JButton dxButton = new JButton("DS:DX");
    dxButton.setToolTipText("Show memory at data pointer");
    dxButton.addActionListener(event -> setMemoryView(MemoryView.DS_DX));
    JButton bxButton = new JButton("ES:BX");
    bxButton.setToolTipText("Show memory at extra base pointer");
    bxButton.addActionListener(event -> setMemoryView(MemoryView.ES_BX));
    quickJumps.add(codeButton);
    quickJumps.add(stackButton);
    quickJumps.add(dataButton);
    quickJumps.add(extraDataButton);
    quickJumps.add(dxButton);
    quickJumps.add(bxButton);

    JToolBar addressControls = new JToolBar();
    addressControls.setFloatable(false);
    JButton previousButton = new JButton("-16");
    previousButton.setToolTipText("Move back 16 bytes (Page Up)");
    previousButton.addActionListener(event -> adjustMemoryOffset(-16));
    JButton nextButton = new JButton("+16");
    nextButton.setToolTipText("Move forward 16 bytes (Page Down)");
    nextButton.addActionListener(event -> adjustMemoryOffset(16));
    JButton goToButton = new JButton("Go to...");
    goToButton.addActionListener(event -> promptMemoryAddress());
    JButton exportButton = new JButton("Export");
    exportButton.setToolTipText("Write 256 bytes from the current memory address to both dump files");
    exportButton.addActionListener(event -> exportMemoryDump());
    addressControls.add(previousButton);
    addressControls.add(nextButton);
    addressControls.add(goToButton);
    addressControls.add(exportButton);

    JPanel content = new JPanel(new BorderLayout());
    JPanel controls = new JPanel(new BorderLayout());
    controls.add(quickJumps, BorderLayout.NORTH);
    controls.add(addressControls, BorderLayout.SOUTH);
    content.add(controls, BorderLayout.NORTH);
    content.add(new JScrollPane(area), BorderLayout.CENTER);
    bindMemoryShortcut(content, area, KeyEvent.VK_D, "memory-ds-si",
        () -> setMemoryView(MemoryView.DATA));
    bindMemoryShortcut(content, area, KeyEvent.VK_E, "memory-es-di",
        () -> setMemoryView(MemoryView.ES_DI));
    bindMemoryShortcut(content, area, KeyEvent.VK_X, "memory-ds-dx",
        () -> setMemoryView(MemoryView.DS_DX));
    bindMemoryShortcut(content, area, KeyEvent.VK_B, "memory-es-bx",
        () -> setMemoryView(MemoryView.ES_BX));
    bindMemoryShortcut(content, area, KeyEvent.VK_S, "memory-ss-sp",
        () -> setMemoryView(MemoryView.STACK));
    bindMemoryShortcut(content, area, KeyEvent.VK_PAGE_UP, "memory-previous",
        () -> adjustMemoryOffset(-16));
    bindMemoryShortcut(content, area, KeyEvent.VK_PAGE_DOWN, "memory-next",
        () -> adjustMemoryOffset(16));

    JInternalFrame internalFrame = new JInternalFrame("Memory", true, true, true, true);
    internalFrame.setContentPane(content);
    internalFrame.setBounds(x, y, width, height);
    internalFrame.setVisible(true);
    desktopPane.add(internalFrame);
    return area;
  }

  private static JTextArea createTextArea(String initialText) {
    JTextArea area = new JTextArea(initialText);
    area.setEditable(false);
    area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
    area.setBackground(debugBackground);
    area.setForeground(debugForeground);
    area.setCaretColor(debugForeground);
    area.setLineWrap(false);
    return area;
  }

  private static void showCpuLogDialog() {
    JDialog dialog = new JDialog(frame, "CPU Log", true);

    CpuLog cpuLog = CpuLog.getInstance();
    cpuLog.setLifecycleListener(
        () -> Debug_gui.DEBUG_ShowMsg("%s\n", cpuLog.formatStartMessage()),
        () -> Debug_gui.DEBUG_ShowMsg("%s\n", cpuLog.formatStopMessage()));
    cpuLog.setCompletionListener(() -> {
      Debug.DEBUG_Pause();
      Debug_gui.DEBUG_ShowMsg(
          "DEBUG: CPULOG.TXT completed; debugger paused.\n");
    });
    JComboBox<CpuLog.LogType> typeField =
        new JComboBox<>(CpuLog.LogType.values());
    if (cpuLog.isActive()) {
      typeField.setSelectedItem(cpuLog.getLogType());
    }
    JTextField countField = new JTextField("20000");

    JButton startButton = new JButton(
        cpuLog.isActive() ? "Restart" : "Start");
    startButton.addActionListener(event -> {
      int count;
      try {
        count = Integer.parseInt(countField.getText().trim());
        if (count < 0) {
          throw new NumberFormatException();
        }
      } catch (NumberFormatException e) {
        JOptionPane.showMessageDialog(dialog,
            "Enter a non-negative instruction count; use 0 for unlimited.",
            "Invalid instruction count", JOptionPane.ERROR_MESSAGE);
        return;
      }
      CpuLog.LogType type = (CpuLog.LogType) typeField.getSelectedItem();
      cpuLog.start(type, count);
      if (cpuLog.getLastError() != null) {
        JOptionPane.showMessageDialog(dialog,
            "CPULOG.TXT could not be created: " + cpuLog.getLastError(),
            "CPU log error", JOptionPane.ERROR_MESSAGE);
        return;
      }
      if (!cpuLog.isActive()) {
        return;
      }
      dialog.dispose();
    });

    JButton stopButton = new JButton("Stop");
    stopButton.setEnabled(cpuLog.isActive());
    stopButton.addActionListener(event -> {
      cpuLog.stop();
      dialog.dispose();
    });

    JButton closeButton = new JButton("Close");
    closeButton.addActionListener(event -> dialog.dispose());

    JPanel content = new JPanel(new BorderLayout(8, 8));
    content.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 10, 10, 10));

    JPanel fields = new JPanel(new GridLayout(2, 2, 8, 8));
    fields.add(new javax.swing.JLabel("Log type"));
    fields.add(typeField);
    fields.add(new javax.swing.JLabel("Instruction count (0 = unlimited)"));
    fields.add(countField);
    content.add(fields, BorderLayout.CENTER);

    JPanel buttons = new JPanel(new GridLayout(1, 3, 8, 8));
    buttons.add(startButton);
    buttons.add(stopButton);
    buttons.add(closeButton);
    content.add(buttons, BorderLayout.SOUTH);

    dialog.setContentPane(content);
    dialog.setSize(500, 180);
    dialog.setMinimumSize(new java.awt.Dimension(500, 180));
    dialog.setLocationRelativeTo(frame);
    dialog.setVisible(true);
  }

  private static void showBreakpointsDialog() {
    JDialog dialog = new JDialog(frame, "Breakpoints", true);
    DefaultListModel<Debug.BreakpointDetails> breakpointModel = new DefaultListModel<>();
    for (Debug.BreakpointDetails breakpoint : Debug.DEBUG_GetBreakpoints()) {
      breakpointModel.addElement(breakpoint);
    }

    JList<Debug.BreakpointDetails> breakpointList = new JList<>(breakpointModel);
    breakpointList.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
    breakpointList.setCellRenderer((list, breakpoint, index, selected, focused) -> {
      javax.swing.JLabel label = new javax.swing.JLabel(
          String.format(Locale.ROOT, "[%s] %s %s",
              breakpoint.getType(), breakpoint.isEnabled() ? "Enabled" : "Disabled",
              breakpoint.getAddressLabel()));
      label.setOpaque(true);
      label.setBackground(selected ? list.getSelectionBackground() : list.getBackground());
      label.setForeground(selected ? list.getSelectionForeground() : list.getForeground());
      return label;
    });

    JTextField addressField = new JTextField(String.format(Locale.ROOT, "%04X:%08X",
        CPU_Regs.reg_csVal.dword & 0xFFFF, CPU_Regs.reg_eip));
    JComboBox<Debug.BreakpointType> typeField =
        new JComboBox<>(Debug.BreakpointType.values());

    JButton addButton = new JButton("Add");
    addButton.addActionListener(event -> {
      String input = addressField.getText().trim();
      String[] parts = input.split(":", -1);
      if (parts.length != 2
          || !parts[0].matches("(?i)[0-9a-f]{1,4}")
          || !parts[1].matches("(?i)[0-9a-f]{1,8}")) {
        JOptionPane.showMessageDialog(dialog,
            "Enter an address as segment:offset using hexadecimal digits.",
            "Invalid breakpoint address", JOptionPane.ERROR_MESSAGE);
        return;
      }
      int segment = Integer.parseInt(parts[0], 16);
      int offset = Integer.parseInt(parts[1], 16);
      int linearAddress = resolveMemoryAddress(segment, offset);
      Debug.BreakpointType type =
          (Debug.BreakpointType) typeField.getSelectedItem();
      if (type == Debug.BreakpointType.MEMORY) {
        Debug.DEBUG_AddMemoryBreakpoint(segment, offset, linearAddress);
      } else {
        Debug.DEBUG_AddInstructionBreakpoint(segment, offset, linearAddress);
      }
      breakpointModel.clear();
      for (Debug.BreakpointDetails breakpoint : Debug.DEBUG_GetBreakpoints()) {
        breakpointModel.addElement(breakpoint);
      }
    });

    JButton currentButton = new JButton("Add current");
    currentButton.addActionListener(event -> {
      Debug.DEBUG_AddInstructionBreakpoint(
          CPU_Regs.reg_csVal.dword & 0xFFFF,
          CPU_Regs.reg_eip,
          displayedCodeAddress);
      breakpointModel.clear();
      for (Debug.BreakpointDetails breakpoint : Debug.DEBUG_GetBreakpoints()) {
        breakpointModel.addElement(breakpoint);
      }
    });

    JButton removeButton = new JButton("Remove");
    removeButton.addActionListener(event -> {
      Debug.BreakpointDetails breakpoint = breakpointList.getSelectedValue();
      if (breakpoint != null) {
        Debug.DEBUG_RemoveBreakpoint(
            breakpoint.getType(), breakpoint.getSegment(), breakpoint.getOffset(),
            breakpoint.getLinearAddress());
        breakpointModel.clear();
        for (Debug.BreakpointDetails remaining : Debug.DEBUG_GetBreakpoints()) {
          breakpointModel.addElement(remaining);
        }
      }
    });

    JButton toggleEnabledButton = new JButton("Enable/Disable");
    toggleEnabledButton.addActionListener(event -> {
      Debug.BreakpointDetails breakpoint = breakpointList.getSelectedValue();
      if (breakpoint != null) {
        Debug.DEBUG_SetBreakpointEnabled(
            breakpoint.getType(), breakpoint.getSegment(), breakpoint.getOffset(),
            breakpoint.getLinearAddress(), !breakpoint.isEnabled());
        breakpointModel.clear();
        for (Debug.BreakpointDetails remaining : Debug.DEBUG_GetBreakpoints()) {
          breakpointModel.addElement(remaining);
        }
      }
    });

    JButton clearButton = new JButton("Clear all");
    clearButton.addActionListener(event -> {
      Debug.DEBUG_ClearBreakpoints();
      breakpointModel.clear();
    });

    JButton closeButton = new JButton("Close");
    closeButton.addActionListener(event -> dialog.dispose());

    JPanel addressPanel = new JPanel(new BorderLayout(5, 5));
    addressPanel.add(addressField, BorderLayout.CENTER);
    JPanel addressButtons = new JPanel(new GridLayout(1, 3, 5, 5));
    addressButtons.add(typeField);
    addressButtons.add(addButton);
    addressButtons.add(currentButton);
    addressPanel.add(addressButtons, BorderLayout.EAST);

    JPanel listButtons = new JPanel(new GridLayout(1, 4, 5, 5));
    listButtons.add(removeButton);
    listButtons.add(toggleEnabledButton);
    listButtons.add(clearButton);
    listButtons.add(closeButton);

    JPanel content = new JPanel(new BorderLayout(5, 5));
    content.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 10, 10, 10));
    content.add(addressPanel, BorderLayout.NORTH);
    content.add(new JScrollPane(breakpointList), BorderLayout.CENTER);
    content.add(listButtons, BorderLayout.SOUTH);

    dialog.setContentPane(content);
    dialog.setSize(760, 360);
    dialog.setMinimumSize(new java.awt.Dimension(760, 360));
    dialog.setLocationRelativeTo(frame);
    dialog.setVisible(true);
  }

  private static void promptMemoryAddress() {
    String input = JOptionPane.showInputDialog(frame,
        "Enter a real-mode segment:offset address in hex (for example 1234:00AB):",
        "0000:0000");
    if (input == null) {
      return;
    }
    String[] parts = input.trim().split(":", -1);
    if (parts.length != 2 || !parts[0].matches("(?i)[0-9a-f]{1,4}")
        || !parts[1].matches("(?i)[0-9a-f]{1,4}")) {
      JOptionPane.showMessageDialog(frame,
          "Enter an address as segment:offset using up to four hexadecimal digits per value.",
          "Invalid memory address", JOptionPane.ERROR_MESSAGE);
      return;
    }
    int segment = Integer.parseInt(parts[0], 16);
    int offset = Integer.parseInt(parts[1], 16);
    customMemorySegment = segment;
    customMemoryOffset = offset;
    setMemoryView(MemoryView.CUSTOM);
  }

  private static void exportMemoryDump() {
    String input = JOptionPane.showInputDialog(frame, "How many bytes should be exported?");
    if (input == null) {
      return;
    }
    long length;
    try {
      length = Long.parseLong(input.trim());
      if (length <= 0 || length > 0xFFFFFFFFL) {
        throw new NumberFormatException();
      }
    } catch (NumberFormatException e) {
      JOptionPane.showMessageDialog(frame,
          "Enter a positive byte count up to 4294967295.",
          "Invalid memory dump length", JOptionPane.ERROR_MESSAGE);
      return;
    }

    try {
      MemDump.export(memorySnapshotSegment, memorySnapshotOffset,
          memorySnapshotAddress, length);
    } catch (IOException e) {
      DEBUG_ShowMsg("DEBUG: Memory dump failed: %s\n", e.getMessage());
      return;
    }
    DEBUG_ShowMsg("DEBUG: Exported %d bytes to MEMDUMP.TXT and MEMDUMP.BIN\n", length);
  }

  private static void bindMemoryShortcut(JPanel content, JTextArea area, int keyCode,
      String actionName, Runnable action) {
    int modifiers = keyCode == KeyEvent.VK_PAGE_UP || keyCode == KeyEvent.VK_PAGE_DOWN
        ? 0 : InputEvent.ALT_DOWN_MASK;
    KeyStroke keyStroke = KeyStroke.getKeyStroke(keyCode, modifiers);
    content.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
        .put(keyStroke, actionName);
    area.getInputMap(JComponent.WHEN_FOCUSED).put(keyStroke, actionName);
    javax.swing.AbstractAction shortcut = new javax.swing.AbstractAction() {
      public void actionPerformed(java.awt.event.ActionEvent event) {
        action.run();
      }
    };
    content.getActionMap().put(actionName, shortcut);
    area.getActionMap().put(actionName, shortcut);
  }

  private static void setMemoryView(MemoryView view) {
    memoryView = view;
    memoryOffsetDelta = 0;
    memorySnapshotAddress = switch (view) {
      case CODE -> setMemorySnapshot(
          CPU_Regs.reg_csVal.dword, CPU_Regs.reg_eip, CPU_Regs.reg_csPhys.dword);
      case STACK -> {
        int offset = getMemoryRegisterOffset(CPU_Regs.reg_esp.dword);
        yield setMemorySnapshot(CPU_Regs.reg_ssVal.dword, offset, CPU_Regs.reg_ssPhys.dword);
      }
      case ES_DI -> {
        int offset = getMemoryRegisterOffset(CPU_Regs.reg_edi.dword);
        yield setMemorySnapshot(CPU_Regs.reg_esVal.dword, offset, CPU_Regs.reg_esPhys.dword);
      }
      case DS_DX -> {
        int offset = getMemoryRegisterOffset(CPU_Regs.reg_edx.dword);
        yield setMemorySnapshot(CPU_Regs.reg_dsVal.dword, offset, CPU_Regs.reg_dsPhys.dword);
      }
      case ES_BX -> {
        int offset = getMemoryRegisterOffset(CPU_Regs.reg_ebx.dword);
        yield setMemorySnapshot(CPU_Regs.reg_esVal.dword, offset, CPU_Regs.reg_esPhys.dword);
      }
      case CUSTOM -> setMemorySnapshot(customMemorySegment, customMemoryOffset);
      case DATA -> {
        int offset = getMemoryRegisterOffset(CPU_Regs.reg_esi.dword);
        yield setMemorySnapshot(CPU_Regs.reg_dsVal.dword, offset, CPU_Regs.reg_dsPhys.dword);
      }
    };
    refreshMemoryPanel();
  }

  private static int setMemorySnapshot(int segment, int offset) {
    memorySnapshotSegment = segment & 0xFFFF;
    memorySnapshotOffset = offset;
    return resolveMemoryAddress(segment, offset);
  }

  private static int setMemorySnapshot(int segment, int offset, int segmentBase) {
    memorySnapshotSegment = segment & 0xFFFF;
    memorySnapshotOffset = offset;
    return segmentBase + offset;
  }

  private static void adjustMemoryOffset(int delta) {
    memorySnapshotAddress += delta;
    memorySnapshotOffset += delta;
    memoryOffsetDelta = 0;
    refreshMemoryPanel();
  }

  private static void refreshMemoryPanel() {
    if (Debug.DEBUG_IsPaused()) {
      Runnable refresh = () -> {
        if (panelAreas != null && Debug.DEBUG_IsPaused()) {
          synchronized (logBuff) {
            drawData();
            updatePanel(DATA_PANEL, screen, 5, 14);
          }
        }
      };
      if (SwingUtilities.isEventDispatchThread()) {
        refresh.run();
      } else {
        SwingUtilities.invokeLater(refresh);
      }
    }
  }

  private static void updateDebuggerControls() {
    boolean pauseRequested = Debug.DEBUG_IsPauseRequested();
    boolean paused = Debug.DEBUG_IsPaused();
    if (pauseButton != null) {
      pauseButton.setEnabled(!pauseRequested);
    }
    if (runButton != null) {
      runButton.setEnabled(pauseRequested);
    }
    if (stepButton != null) {
      stepButton.setEnabled(paused);
    }
  }

  public static void DEBUG_UpdateControls() {
    Runnable update = Debug_gui::updateDebuggerControls;
    if (SwingUtilities.isEventDispatchThread()) {
      update.run();
    } else {
      SwingUtilities.invokeLater(update);
    }
  }

  public static void DEBUG_RefreshScreen() {
    Runnable refresh = () -> {
      if (Debug.DEBUG_IsPaused()) {
        DEBUG_DrawScreen();
      }
    };
    if (SwingUtilities.isEventDispatchThread()) {
      refresh.run();
    } else {
      SwingUtilities.invokeLater(refresh);
    }
  }

  public static void DEBUG_RefreshCode() {
    Runnable refresh = () -> {
      if (panelAreas != null && Debug.DEBUG_IsPaused()) {
        synchronized (logBuff) {
          drawCode();
          updatePanel(CODE_PANEL, screen, 14, 26);
        }
      }
    };
    if (SwingUtilities.isEventDispatchThread()) {
      refresh.run();
    } else {
      SwingUtilities.invokeLater(refresh);
    }
  }

  private static void addText(int row, int column, String text) {
    for (int i = 0; i < text.length() && column + i < SCREEN_COLUMNS; i++) {
      screen[row][column + i] = text.charAt(i);
    }
  }

  private static void renderScreen() {
    if (panelAreas == null || !Debug.DEBUG_IsPaused()) {
      return;
    }
    synchronized (logBuff) {
      char[][] displayed = displayedRows();
      updatePanel(REGISTERS_PANEL, displayed, 0, 5);
      updatePanel(DATA_PANEL, displayed, 5, 14);
      updatePanel(CODE_PANEL, displayed, 14, 26);
      updatePanel(VARIABLES_PANEL, displayed, 26, 31);
      updatePanel(OUTPUT_PANEL, displayed, 31, SCREEN_ROWS);
    }
  }

  private static void renderOutput() {
    if (panelAreas == null) {
      return;
    }
    synchronized (logBuff) {
      char[][] displayed = displayedRows();
      updatePanel(OUTPUT_PANEL, displayed, 31, SCREEN_ROWS);
    }
  }

  private static char[][] displayedRows() {
    char[][] displayed = new char[SCREEN_ROWS][SCREEN_COLUMNS];
    for (int row = 0; row < SCREEN_ROWS; row++) {
      System.arraycopy(screen[row], 0, displayed[row], 0, SCREEN_COLUMNS);
    }

    List<String> lines = extractLogBufferLines();
    int start = Math.max(0, lines.size() - OUTPUT_ROWS);
    for (int i = start; i < lines.size(); i++) {
      String line = lines.get(i);
      int row = OUTPUT_ROW + i - start;
      for (int column = 0; column < line.length(); column++) {
        displayed[row][column] = line.charAt(column);
      }
    }
    return displayed;
  }

  private static List<String> extractLogBufferLines() {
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
    return lines;
  }

  private static void updatePanel(int panel, char[][] rows, int firstRow, int endRow) {
    StringBuilder text = new StringBuilder((endRow - firstRow) * (SCREEN_COLUMNS + 1));
    for (int row = firstRow; row < endRow; row++) {
      int endColumn = SCREEN_COLUMNS;
      while (endColumn > 0 && rows[row][endColumn - 1] == ' ') {
        endColumn--;
      }
      text.append(rows[row], 0, endColumn);
      if (row + 1 < endRow) {
        text.append('\n');
      }
    }
    JTextArea area = panelAreas[panel];
    String content = text.toString();
    if (content.equals(area.getText())) {
      return;
    }
    area.setText(content);
    area.setCaretPosition(0);
  }

  private static void bindScrollKey(int keyCode, int scroll) {
    String actionName = "scroll-" + keyCode;
    JTextArea outputArea = panelAreas[OUTPUT_PANEL];
    outputArea.getInputMap().put(KeyStroke.getKeyStroke(keyCode, 0), actionName);
    outputArea.getActionMap().put(actionName, new javax.swing.AbstractAction() {
      public void actionPerformed(java.awt.event.ActionEvent event) {
        DEBUG_RefreshPage(scroll);
      }
    });
  }
}
