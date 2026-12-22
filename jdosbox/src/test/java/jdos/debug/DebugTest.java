package jdos.debug;

import static org.assertj.core.api.Assertions.assertThat;

import jdos.cpu.Callback;
import jdos.cpu.CPU_Regs;
import jdos.cpu.Paging;
import jdos.hardware.Memory;
import jdos.misc.setup.Property;
import jdos.misc.setup.Section_prop;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

@ResourceLock("jdosbox-static-state")
class DebugTest {

  @BeforeEach
  void setUp() {
    Section_prop section = new Section_prop("dosbox");
    section.Add_int("memsize", Property.Changeable.OnlyAtStart, 4);
    Paging.PAGING_Init.call(section);
    Memory.MEM_Init.call(section);
    Callback.CALLBACK_Init.call(null);
    Debug.DEBUG_Init.call(null);
  }

  @AfterEach
  void tearDown() {
    Debug.DEBUG_ClearBreakpoints();
    Memory.MEM_ShutDown.call(null);
    Paging.PAGING_ShutDown.call(null);
  }

  @Test
  void debuggerBreakpointCallbackHasARegisteredHandler() {
    assertThat(Callback.CallBack_Handlers[Debug.debugCallback]).isNotNull();
    assertThat(Callback.CallBack_Handlers[Debug.debugCallback].getName())
        .isEqualTo("debug breakpoint");
  }

  @Test
  void debuggerBreakpointCallbackPausesWithoutReturningAnError() {
    int result = Callback.CallBack_Handlers[Debug.debugCallback].call();

    assertThat(result).isEqualTo(Callback.CBRET_NONE);
    assertThat(Debug.DEBUG_IsPauseRequested()).isTrue();
    Debug.DEBUG_Resume();
  }

  @Test
  void instructionBreakpointMatchesSegmentAndOffsetNotLinearAddress() {
    Debug.DEBUG_AddInstructionBreakpoint(0x0A21, 0, 0xA210);
    CPU_Regs.reg_csPhys.dword = 0xA210;
    CPU_Regs.reg_eip = 0;
    CPU_Regs.reg_csVal.dword = 0x2313;

    assertThat(Debug.DEBUG_Breakpoint()).isFalse();

    CPU_Regs.reg_csVal.dword = 0x0A21;
    assertThat(Debug.DEBUG_Breakpoint()).isTrue();
  }
}
