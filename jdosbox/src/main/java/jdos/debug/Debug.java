package jdos.debug;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import jdos.cpu.CPU_Regs;
import jdos.cpu.Callback;
import jdos.cpu.CallbackType;
import jdos.gui.Main;
import jdos.hardware.Memory;
import jdos.misc.setup.Section;

public class Debug {

  public static final int INSTRUCTION = 1;
  public static final int FETCHB = 2;
  public static final int FETCHW = 3;
  public static final int FETCHD = 4;
  public static final int EAX = 5;
  public static final int EBX = 6;
  public static final int ECX = 7;
  public static final int EDX = 8;
  public static final int EDI = 9;
  public static final int EIP = 10;
  public static final int ESP = 11;
  public static final int EBP = 12;
  public static final int ESI = 13;
  public static final int FLAGS = 14;

  public static final int FPU_REG0 = 15;
  public static final int FPU_REG1 = 16;
  public static final int FPU_REG2 = 17;
  public static final int FPU_REG3 = 18;
  public static final int FPU_REG4 = 19;
  public static final int FPU_REG5 = 20;
  public static final int FPU_REG6 = 21;
  public static final int FPU_REG7 = 22;
  public static final int FPU_REG8 = 23;
  public static final int FPU_CW = 24;
  public static final int FPU_CW_MASK = 25;
  public static final int FPU_SW = 26;
  public static final int FPU_TOP = 27;
  public static final int FPU_ROUND = 28;
  public static final int ES = 29;
  public static final int CS = 30;
  public static final int SS = 31;
  public static final int DS = 32;
  public static final int FS = 33;
  public static final int GS = 34;

  public static final int READB = 35;
  public static final int READW = 36;
  public static final int READD = 37;
  public static final int WRITEB = 38;
  public static final int WRITEW = 39;
  public static final int WRITED = 40;
  public static final int PROG = 41;
  public static final int CALLBACK = 42;
  public static final int CSEIP1 = 43;
  public static final int CSEIP2 = 44;
  public static final int CSEIP3 = 45;
  public static final int CSEIP4 = 46;
  public static final int DONE = 47;
  public static final int INSTRUCTION_DONE = 48;


  static public final int TYPE_CPU = 0x01;
  static public final int TYPE_INT10 = 0x02;


  static public final int MASK = TYPE_CPU;


  static public /*Bitu*/ int cycle_count;
  static public /*Bitu*/ int debugCallback;
  private static int skipBreakpointAddress = Integer.MIN_VALUE;

  private static final Callback.Handler DEBUG_CALLBACK_HANDLER = new Callback.Handler() {
    @Override
    public int call() {
      DEBUG_Pause();
      return Callback.CBRET_NONE;
    }

    @Override
    public String getName() {
      return "debug breakpoint";
    }
  };

  private static volatile boolean debuggerPaused;
  private static volatile boolean debuggerStopped;
  private static volatile boolean stepRequested;
  private static volatile boolean singleStepPending;
  private static volatile boolean hasBreakpoints;
  private static final Map<String, BreakpointDetails> breakpointDetails = new HashMap<>();

  public enum BreakpointType {
    INSTRUCTION,
    MEMORY
  }

  private static void skipBreakpointAtCurrentInstruction() {
    skipBreakpointAddress = CPU_Regs.reg_csPhys.dword + CPU_Regs.reg_eip;
  }

  public static class BreakpointDetails {
    private final BreakpointType type;
    private final int segment;
    private final int offset;
    private final int linearAddress;
    private boolean enabled;
    private int observedValue;

    public BreakpointDetails(BreakpointType type, int segment, int offset,
        int linearAddress, boolean enabled) {
      this.type = type;
      this.segment = segment;
      this.offset = offset;
      this.linearAddress = linearAddress;
      this.enabled = enabled;
      this.observedValue = readMemoryByte(linearAddress);
    }

    public BreakpointType getType() {
      return type;
    }

    public int getSegment() {
      return segment;
    }

    public int getOffset() {
      return offset;
    }

    public int getLinearAddress() {
      return linearAddress;
    }

    public boolean isEnabled() {
      return enabled;
    }

    public int getObservedValue() {
      return observedValue;
    }

    public void setObservedValue(int observedValue) {
      this.observedValue = observedValue;
    }

    public void setEnabled(boolean enabled) {
      this.enabled = enabled;
    }

    public String getAddressLabel() {
      return String.format(java.util.Locale.ROOT, "%04X:%08X  linear %08X",
          segment & 0xFFFF, offset & 0xFFFFFFFF, linearAddress);
    }
  }

  public static void DEBUG_Pause() {
    debuggerPaused = true;
    debuggerStopped = false;
    stepRequested = false;
    singleStepPending = false;
    Debug_gui.DEBUG_UpdateControls();
  }

  public static void DEBUG_Resume() {
    stepRequested = false;
    singleStepPending = false;
    debuggerPaused = false;
    debuggerStopped = false;
    Debug_gui.DEBUG_UpdateControls();
  }

  public static void DEBUG_Step() {
    if (!debuggerStopped) {
      return;
    }
    debuggerPaused = true;
    stepRequested = true;
    debuggerStopped = false;
    Debug_gui.DEBUG_UpdateControls();
  }

  public static boolean DEBUG_ConsumeSingleStep() {
    if (!singleStepPending) {
      return false;
    }
    singleStepPending = false;
    debuggerStopped = false;
    return true;
  }

  public static boolean DEBUG_IsPaused() {
    return debuggerStopped;
  }

  public static boolean DEBUG_IsPauseRequested() {
    return debuggerPaused;
  }

  public static boolean DEBUG_ShouldCheck() {
    return debuggerPaused || hasBreakpoints;
  }

  public static boolean DEBUG_WaitIfPaused() {
    boolean waited = false;
    while (debuggerPaused) {
      waited = true;
      if (!debuggerStopped) {
        debuggerStopped = true;
        Debug_gui.DEBUG_UpdateControls();
        Debug_gui.DEBUG_RefreshScreen();
      }
      Main.GFX_Events();
      if (stepRequested) {
        stepRequested = false;
        singleStepPending = true;
        debuggerStopped = false;
        skipBreakpointAtCurrentInstruction();
        Debug_gui.DEBUG_UpdateControls();
        return true;
      }
      if (singleStepPending) {
        return false;
      }
      if (!debuggerPaused) {
        break;
      }
      Main.Delay(10);
    }
    debuggerStopped = false;
    if (waited) {
      skipBreakpointAtCurrentInstruction();
    }
    return waited;
  }

  static public void DEBUG_HeavyWriteLogInstruction() {
  }

  static public boolean DEBUG_IntBreakpoint(/*Bit8u*/int intNum) {
    return false;
  }

  static public boolean DEBUG_HeavyIsBreakpoint() {
    CpuLog.getInstance().logCurrentInstruction();
    return DEBUG_Breakpoint();
  }

  static public boolean DEBUG_Breakpoint() {
    int address = CPU_Regs.reg_csPhys.dword + CPU_Regs.reg_eip;
    if (address == skipBreakpointAddress) {
      return false;
    }
    skipBreakpointAddress = Integer.MIN_VALUE;

    synchronized (breakpointDetails) {
      BreakpointDetails instruction = breakpointDetails.get(
          breakpointKey(BreakpointType.INSTRUCTION,
              CPU_Regs.reg_csVal.dword & 0xFFFF, CPU_Regs.reg_eip, address));
      if (instruction != null && instruction.isEnabled()) {
        return true;
      }
    }

    synchronized (breakpointDetails) {
      for (BreakpointDetails details : breakpointDetails.values()) {
        if (details.getType() != BreakpointType.MEMORY || !details.isEnabled()) {
          continue;
        }
        int value = readMemoryByte(details.getLinearAddress());
        if (details.getObservedValue() >= 0
            && value >= 0
            && details.getObservedValue() != value) {
          details.setObservedValue(value);
          return true;
        }
        if (details.getObservedValue() < 0 && value >= 0) {
          details.setObservedValue(value);
        }
      }
    }
    return false;
  }

  public static boolean DEBUG_ToggleBreakpoint() {
    return DEBUG_ToggleBreakpointAt(
        CPU_Regs.reg_csVal.dword & 0xFFFF,
        CPU_Regs.reg_eip,
        CPU_Regs.reg_csPhys.dword + CPU_Regs.reg_eip);
  }

  public static boolean DEBUG_ToggleBreakpointAt(int address) {
    return DEBUG_ToggleBreakpointAt(
        CPU_Regs.reg_csVal.dword & 0xFFFF, CPU_Regs.reg_eip, address);
  }

  public static boolean DEBUG_ToggleBreakpointAt(int segment, int offset, int address) {
    boolean added;
    synchronized (breakpointDetails) {
      String key = breakpointKey(BreakpointType.INSTRUCTION, segment, offset, address);
      if (breakpointDetails.remove(key) != null) {
        updateHasBreakpoints();
        added = false;
      } else {
        breakpointDetails.put(
            key,
            new BreakpointDetails(BreakpointType.INSTRUCTION, segment, offset, address, true));
        updateHasBreakpoints();
        added = true;
      }
    }
    refreshBreakpointViews();
    return added;
  }

  public static void DEBUG_AddBreakpointAt(int address) {
    DEBUG_AddInstructionBreakpoint(
        CPU_Regs.reg_csVal.dword & 0xFFFF, CPU_Regs.reg_eip, address);
  }

  public static void DEBUG_RemoveBreakpointAt(int address) {
    DEBUG_RemoveBreakpointAt(
        CPU_Regs.reg_csVal.dword & 0xFFFF, CPU_Regs.reg_eip, address);
  }

  public static void DEBUG_RemoveBreakpointAt(int segment, int offset, int address) {
    synchronized (breakpointDetails) {
      breakpointDetails.remove(
          breakpointKey(BreakpointType.INSTRUCTION, segment, offset, address));
      updateHasBreakpoints();
    }
    refreshBreakpointViews();
  }

  public static void DEBUG_ClearBreakpoints() {
    synchronized (breakpointDetails) {
      breakpointDetails.clear();
      updateHasBreakpoints();
    }
    refreshBreakpointViews();
  }

  public static void DEBUG_AddInstructionBreakpoint(int segment, int offset, int address) {
    synchronized (breakpointDetails) {
      breakpointDetails.put(
          breakpointKey(BreakpointType.INSTRUCTION, segment, offset, address),
          new BreakpointDetails(BreakpointType.INSTRUCTION, segment, offset, address, true));
      updateHasBreakpoints();
    }
    refreshBreakpointViews();
  }

  public static void DEBUG_AddMemoryBreakpoint(int segment, int offset, int address) {
    synchronized (breakpointDetails) {
      breakpointDetails.put(
          breakpointKey(BreakpointType.MEMORY, segment, offset, address),
          new BreakpointDetails(BreakpointType.MEMORY, segment, offset, address, true));
      updateHasBreakpoints();
    }
    refreshBreakpointViews();
  }

  public static void DEBUG_RemoveBreakpoint(BreakpointType type, int address) {
    DEBUG_RemoveBreakpoint(
        type, CPU_Regs.reg_csVal.dword & 0xFFFF, CPU_Regs.reg_eip, address);
  }

  public static void DEBUG_RemoveBreakpoint(
      BreakpointType type, int segment, int offset, int address) {
    synchronized (breakpointDetails) {
      breakpointDetails.remove(breakpointKey(type, segment, offset, address));
      updateHasBreakpoints();
    }
    refreshBreakpointViews();
  }

  public static void DEBUG_SetBreakpointEnabled(BreakpointType type, int address,
      boolean enabled) {
    DEBUG_SetBreakpointEnabled(
        type, CPU_Regs.reg_csVal.dword & 0xFFFF, CPU_Regs.reg_eip, address, enabled);
  }

  public static void DEBUG_SetBreakpointEnabled(
      BreakpointType type, int segment, int offset, int address, boolean enabled) {
    synchronized (breakpointDetails) {
      BreakpointDetails details = breakpointDetails.get(
          breakpointKey(type, segment, offset, address));
      if (details != null) {
        details.setEnabled(enabled);
        if (enabled) {
          details.setObservedValue(readMemoryByte(details.getLinearAddress()));
        }
        updateHasBreakpoints();
      }
    }
    refreshBreakpointViews();
  }

  public static List<BreakpointDetails> DEBUG_GetBreakpoints() {
    synchronized (breakpointDetails) {
      List<BreakpointDetails> result = new ArrayList<>(breakpointDetails.values());
      Collections.sort(result, Comparator
          .comparing((BreakpointDetails details) -> details.getType())
          .thenComparingInt(BreakpointDetails::getLinearAddress));
      return result;
    }
  }

  private static String breakpointKey(
      BreakpointType type, int segment, int offset, int address) {
    if (type == BreakpointType.INSTRUCTION) {
      return type.name() + ":" + (segment & 0xFFFF) + ":" + offset;
    }
    return type.name() + ":" + address;
  }

  private static void updateHasBreakpoints() {
    hasBreakpoints = false;
    for (BreakpointDetails details : breakpointDetails.values()) {
      if (details.isEnabled()) {
        hasBreakpoints = true;
        break;
      }
    }
  }

  private static int readMemoryByte(int address) {
    try {
      return Memory.mem_readb(address) & 0xFF;
    } catch (RuntimeException e) {
      return -1;
    }
  }

  private static void refreshBreakpointViews() {
    if (debuggerStopped) {
      Debug_gui.DEBUG_RefreshCode();
    }
  }

  public static boolean DEBUG_HasBreakpoint(int address) {
    return DEBUG_HasBreakpoint(
        CPU_Regs.reg_csVal.dword & 0xFFFF, CPU_Regs.reg_eip, address);
  }

  public static boolean DEBUG_HasBreakpoint(int segment, int offset, int address) {
    synchronized (breakpointDetails) {
      BreakpointDetails instruction = breakpointDetails.get(
          breakpointKey(BreakpointType.INSTRUCTION, segment, offset, address));
      if (instruction != null && instruction.isEnabled()) {
        return true;
      }
      BreakpointDetails memory = breakpointDetails.get(
          breakpointKey(BreakpointType.MEMORY, segment, offset, address));
      return memory != null && memory.isEnabled();
    }
  }

  public static Section.SectionFunction DEBUG_Init = new Section.SectionFunction() {
    public void call(Section section) {
      CpuLog.getInstance().stop();
      debuggerPaused = false;
      debuggerStopped = false;
      stepRequested = false;
      singleStepPending = false;
      skipBreakpointAddress = Integer.MIN_VALUE;
      synchronized (breakpointDetails) {
        breakpointDetails.clear();
        hasBreakpoints = false;
      }
      debugCallback = Callback.CALLBACK_Allocate();
      if (!Callback.CALLBACK_Setup(
          debugCallback, DEBUG_CALLBACK_HANDLER, CallbackType.CB_IRET, "debug breakpoint")) {
        throw new IllegalStateException("Unable to set up debugger breakpoint callback");
      }
    }
  };

  public static boolean DEBUG_ExitLoop() {
    return false;
  }
}
