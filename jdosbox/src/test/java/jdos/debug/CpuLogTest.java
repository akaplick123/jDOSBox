package jdos.debug;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.ZoneOffset;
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
class CpuLogTest {

  private TrackingOutputStream output;
  private CpuLog cpuLog;

  @BeforeEach
  void setUp() {
    output = new TrackingOutputStream();
    cpuLog = new CpuLog(() -> output, Clock.system(ZoneOffset.UTC));
    Section_prop section = new Section_prop("dosbox");
    section.Add_int("memsize", Property.Changeable.OnlyAtStart, 4);
    Paging.PAGING_Init.call(section);
    Memory.MEM_Init.call(section);
    CPU_Regs.reg_csVal.dword = 0x1234;
    CPU_Regs.reg_csPhys.dword = 0x12340;
    CPU_Regs.reg_eip = 0x00000020;
    CPU_Regs.reg_eax.dword = 0x11223344;
    CPU_Regs.reg_ebx.dword = 0x55667788;
    CPU_Regs.reg_ecx.dword = 0x99AABBCC;
    CPU_Regs.reg_edx.dword = 0xDDEEFF00;
    CPU_Regs.reg_esi.dword = 0;
    CPU_Regs.reg_edi.dword = 0;
    CPU_Regs.reg_ebp.dword = 0;
    CPU_Regs.reg_esp.dword = 0;
    CPU_Regs.reg_dsVal.dword = 0;
    CPU_Regs.reg_esVal.dword = 0;
    CPU_Regs.reg_fsVal.dword = 0;
    CPU_Regs.reg_gsVal.dword = 0;
    CPU_Regs.reg_ssVal.dword = 0;
    CPU_Regs.flags = CPU_Regs.CF | CPU_Regs.ZF;
  }

  @AfterEach
  void tearDown() {
    cpuLog.stop();
    Memory.MEM_ShutDown.call(null);
    Paging.PAGING_ShutDown.call(null);
  }

  @Test
  void coverageLogWritesOnlySegmentAndOffset() {
    cpuLog.start(CpuLog.LogType.COVERAGE, 1);
    cpuLog.logCurrentInstruction();

    assertThat(cpuLog.isActive()).isFalse();
    assertThat(output.toString()).isEqualTo("1234:00000020\n");
    assertThat(output.closed).isTrue();
  }

  @Test
  void fixedLineCountStopsAndClosesOutput() {
    cpuLog.start(CpuLog.LogType.NORMAL, 2);

    cpuLog.logCurrentInstruction();
    assertThat(cpuLog.isActive()).isTrue();
    cpuLog.logCurrentInstruction();

    assertThat(cpuLog.isActive()).isFalse();
    assertThat(output.closed).isTrue();
    assertThat(output.toString().lines().count()).isEqualTo(2);
  }

  @Test
  void unlimitedLogRemainsActive() {
    cpuLog.start(CpuLog.LogType.SHORT, 0);

    cpuLog.logCurrentInstruction();

    assertThat(cpuLog.isActive()).isTrue();
    assertThat(output.closed).isFalse();
  }

  @Test
  void shortLogWritesRegistersWithoutSegmentOverview() {
    cpuLog.start(CpuLog.LogType.SHORT, 1);
    cpuLog.logCurrentInstruction();

    assertThat(output.toString()).isEqualTo(
        "1234:00000020  EAX:11223344 EBX:55667788 ECX:99AABBCC EDX:DDEEFF00 ESI:00000000 EDI:00000000 EBP:00000000 ESP:00000000 CF:1 ZF:1 SF:0 OF:0 AF:0 PF:0 IF:0\n");
  }

  @Test
  void normalLogWritesSegmentOverviewAndAllCommonFlags() {
    CPU_Regs.reg_dsVal.dword = 0x1111;
    CPU_Regs.reg_esVal.dword = 0x2222;
    CPU_Regs.reg_fsVal.dword = 0x3333;
    CPU_Regs.reg_gsVal.dword = 0x4444;
    CPU_Regs.reg_ssVal.dword = 0x5555;
    cpuLog.start(CpuLog.LogType.NORMAL, 1);
    cpuLog.logCurrentInstruction();

    assertThat(output.toString()).isEqualTo(
        "1234:00000020  EAX:11223344 EBX:55667788 ECX:99AABBCC EDX:DDEEFF00 ESI:00000000 EDI:00000000 EBP:00000000 ESP:00000000 DS:1111 ES:2222 FS:3333 GS:4444 SS:5555 CF:1 ZF:1 SF:0 OF:0 AF:0 PF:0 IF:0\n");
  }

  @Test
  void longLogWritesSixteenInstructionBytes() {
    int address = CPU_Regs.reg_csPhys.dword + CPU_Regs.reg_eip;
    for (int i = 0; i < 16; i++) {
      Memory.phys_writeb(address + i, 0x20 + i);
    }
    cpuLog.start(CpuLog.LogType.LONG, 1);
    cpuLog.logCurrentInstruction();

    assertThat(output.toString()).isEqualTo(
        "1234:00000020  20 21 22 23 24 25 26 27 28 29 2A 2B 2C 2D 2E 2F   EAX:11223344 EBX:55667788 ECX:99AABBCC EDX:DDEEFF00 ESI:00000000 EDI:00000000 EBP:00000000 ESP:00000000 DS:0000 ES:0000 FS:0000 GS:0000 SS:0000 CF:1 ZF:1 SF:0 OF:0 AF:0 PF:0 IF:0 TF:0 VM:0 FLG:00000041\n");
  }

  private static final class TrackingOutputStream extends ByteArrayOutputStream {

    private boolean closed;

    @Override
    public void close() throws IOException {
      closed = true;
      super.close();
    }
  }

}
