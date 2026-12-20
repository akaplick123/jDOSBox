package jdos.debug;

import java.util.HashSet;
import java.util.Set;
import jdos.cpu.CPU_Regs;
import jdos.cpu.Callback;
import jdos.gui.Main;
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

  private static volatile boolean debuggerPaused;
  private static volatile boolean debuggerStopped;
  private static volatile boolean stepRequested;
  private static volatile boolean singleStepPending;
  private static volatile boolean hasBreakpoints;
  private static final Set<Integer> breakpoints = new HashSet<>();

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
    return waited;
  }

  static public void DEBUG_HeavyWriteLogInstruction() {

  }

  static public boolean DEBUG_IntBreakpoint(/*Bit8u*/int intNum) {
    return false;
  }

  static public boolean DEBUG_HeavyIsBreakpoint() {
    return false;
  }

  static public boolean DEBUG_Breakpoint() {
    int address = CPU_Regs.reg_csPhys.dword + CPU_Regs.reg_eip;
    synchronized (breakpoints) {
      return breakpoints.contains(address);
    }
  }

  public static boolean DEBUG_ToggleBreakpoint() {
    return DEBUG_ToggleBreakpointAt(CPU_Regs.reg_csPhys.dword + CPU_Regs.reg_eip);
  }

  public static boolean DEBUG_ToggleBreakpointAt(int address) {
    synchronized (breakpoints) {
      if (breakpoints.remove(address)) {
        hasBreakpoints = !breakpoints.isEmpty();
        if (debuggerStopped) {
          Debug_gui.DEBUG_RefreshCode();
        }
        return false;
      }
      breakpoints.add(address);
      hasBreakpoints = true;
      if (debuggerStopped) {
        Debug_gui.DEBUG_RefreshCode();
      }
      return true;
    }
  }

  public static boolean DEBUG_HasBreakpoint(int address) {
    synchronized (breakpoints) {
      return breakpoints.contains(address);
    }
  }

  public static Section.SectionFunction DEBUG_Init = new Section.SectionFunction() {
    public void call(Section section) {
      debuggerPaused = false;
      debuggerStopped = false;
      stepRequested = false;
      singleStepPending = false;
      synchronized (breakpoints) {
        breakpoints.clear();
        hasBreakpoints = false;
      }
      debugCallback = Callback.CALLBACK_Allocate();
    }
  };

  public static boolean DEBUG_ExitLoop() {
    return false;
  }
}
