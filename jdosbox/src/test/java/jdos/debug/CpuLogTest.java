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
    CPU_Regs.SegSet16DS(0);
    CPU_Regs.SegSet16SS(0);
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
  void customLogWritesAddressBytesAndSingleSpacedDisassembly() {
    int address = CPU_Regs.reg_csPhys.dword + CPU_Regs.reg_eip;
    Memory.phys_writeb(address, 0x83);
    Memory.phys_writeb(address + 1, 0xC3);
    Memory.phys_writeb(address + 2, 0x3C);

    cpuLog.start(CpuLog.LogType.CUSTOM, 1);
    cpuLog.logCurrentInstruction();

    assertThat(output.toString()).isEqualTo(
        "1234:00000020 | 83 C3 3C       |  | add bx,003C\n");
  }

  @Test
  void customLogKeepsInstructionBytesBeyondFive() {
    int address = CPU_Regs.reg_csPhys.dword + CPU_Regs.reg_eip;
    int[] instruction = {0x81, 0x06, 0x34, 0x12, 0x78, 0x56};
    for (int i = 0; i < instruction.length; i++) {
      Memory.phys_writeb(address + i, instruction[i]);
    }

    cpuLog.start(CpuLog.LogType.CUSTOM, 1);
    cpuLog.logCurrentInstruction();

    assertThat(output.toString()).startsWith(
        "1234:00000020 | 81 06 34 12 78 56 | ");
  }

  @Test
  void customLogShowsMemoryOperandSegmentAddressAndWordValue() {
    CPU_Regs.SegSet16DS(0x0192);
    CPU_Regs.reg_ebx.word(0x5048);
    int instructionAddress = CPU_Regs.reg_csPhys.dword + CPU_Regs.reg_eip;
    Memory.phys_writeb(instructionAddress, 0x30);
    Memory.phys_writeb(instructionAddress + 1, 0x47);
    Memory.phys_writeb(instructionAddress + 2, 0x05);
    int effectiveAddress = CPU_Regs.reg_dsPhys.dword + 0x504D;
    Memory.phys_writeb(effectiveAddress, 0xFF);
    Memory.phys_writeb(effectiveAddress + 1, 0x46);

    cpuLog.start(CpuLog.LogType.CUSTOM, 1);
    cpuLog.logCurrentInstruction();

    assertThat(output.toString()).isEqualTo(
        "1234:00000020 | 30 47 05       | ds:[504D]=46FF | xor [bx+05],al\n");
  }

  @Test
  void customLogFormatsWordMemoryImmediateAndReadsItsValue() {
    CPU_Regs.SegSet16DS(0x0192);
    int instructionAddress = CPU_Regs.reg_csPhys.dword + CPU_Regs.reg_eip;
    int[] instruction = {0x81, 0x3E, 0xED, 0x29, 0x02, 0x00};
    for (int i = 0; i < instruction.length; i++) {
      Memory.phys_writeb(instructionAddress + i, instruction[i]);
    }
    int operandAddress = CPU_Regs.reg_dsPhys.dword + 0x29ED;
    Memory.phys_writeb(operandAddress, 0x02);
    Memory.phys_writeb(operandAddress + 1, 0x00);

    cpuLog.start(CpuLog.LogType.CUSTOM, 1);
    cpuLog.logCurrentInstruction();

    assertThat(output.toString()).isEqualTo(
        "1234:00000020 | 81 3E ED 29 02 00 | ds:[29ED]=0002 | cmp word [29ED],0002\n");
  }

  @Test
  void fixedLineCountStopsAndClosesOutput() {
    int[] completions = {0};
    cpuLog.setCompletionListener(() -> completions[0]++);
    cpuLog.start(CpuLog.LogType.NORMAL, 2);

    cpuLog.logCurrentInstruction();
    assertThat(cpuLog.isActive()).isTrue();
    cpuLog.logCurrentInstruction();

    assertThat(cpuLog.isActive()).isFalse();
    assertThat(output.closed).isTrue();
    assertThat(output.toString().lines().count()).isEqualTo(2);
    assertThat(completions[0]).isEqualTo(1);
  }

  @Test
  void manualStopDoesNotInvokeCompletion() {
    int[] completions = {0};
    cpuLog.setCompletionListener(() -> completions[0]++);
    cpuLog.start(CpuLog.LogType.NORMAL, 0);

    cpuLog.logCurrentInstruction();
    cpuLog.stop();

    assertThat(completions[0]).isEqualTo(0);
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
    CPU_Regs.SegSet16DS(0x0200);
    int operandAddress = CPU_Regs.reg_dsPhys.dword + CPU_Regs.reg_ebx.word();
    Memory.phys_writeb(operandAddress, 0xCD);
    Memory.phys_writeb(operandAddress + 1, 0xAB);
    int address = CPU_Regs.reg_csPhys.dword + CPU_Regs.reg_eip;
    for (int i = 0; i < 16; i++) {
      Memory.phys_writeb(address + i, 0x20 + i);
    }
    cpuLog.start(CpuLog.LogType.LONG, 1);
    cpuLog.logCurrentInstruction();

    String line = output.toString().stripTrailing();
    assertThat(line).hasSize(248);
    assertThat(line.substring(14, 70)).startsWith("and  [bx+di],ah ds:[7788]=ABCD");
    assertThat(line.substring(74, 82)).isEqualTo("11223344");
    assertThat(line.substring(87, 95)).isEqualTo("55667788");
    assertThat(line.substring(177, 181)).isEqualTo("0200");
    assertThat(line.substring(247, 248)).isEqualTo("0");

    assertThat(output.toString()).isEqualTo(
        "1234:00000020 and  [bx+di],ah ds:[7788]=ABCD"
            + " ".repeat(56 - "and  [bx+di],ah ds:[7788]=ABCD".length())
            + "EAX:11223344 EBX:55667788 ECX:99AABBCC EDX:DDEEFF00"
            + " ESI:00000000 EDI:00000000 EBP:00000000 ESP:00000000"
            + " DS:0200 ES:0000 FS:0000 GS:0000 SS:0000"
            + " CF:1 ZF:1 SF:0 OF:0 AF:0 PF:0 IF:0\n");
  }

  @Test
  void longLogFormatsNegativeBpDisplacementAndReadsFromStackSegment() {
    CPU_Regs.SegSet16SS(0x1000);
    CPU_Regs.reg_ebp.word(0xFCEA);
    int instructionAddress = CPU_Regs.reg_csPhys.dword + CPU_Regs.reg_eip;
    Memory.phys_writeb(instructionAddress, 0x8E);
    Memory.phys_writeb(instructionAddress + 1, 0x46);
    Memory.phys_writeb(instructionAddress + 2, 0xEA);
    int operandAddress = CPU_Regs.reg_ssPhys.dword + 0xFCD4;
    Memory.phys_writeb(operandAddress, 0x97);
    Memory.phys_writeb(operandAddress + 1, 0x3E);

    cpuLog.start(CpuLog.LogType.LONG, 1);
    cpuLog.logCurrentInstruction();

    assertThat(output.toString()).isEqualTo(
        "1234:00000020 mov  es,[bp-16] ss:[FCD4]=3E97"
            + " ".repeat(56 - "mov  es,[bp-16] ss:[FCD4]=3E97".length())
            + "EAX:11223344 EBX:55667788 ECX:99AABBCC EDX:DDEEFF00"
            + " ESI:00000000 EDI:00000000 EBP:0000FCEA ESP:00000000"
            + " DS:0000 ES:0000 FS:0000 GS:0000 SS:1000"
            + " CF:1 ZF:1 SF:0 OF:0 AF:0 PF:0 IF:0\n");
  }

  @Test
  void longLogMatchesOriginalSubBpAxSample() {
    CPU_Regs.reg_csVal.dword = 0x4BD8;
    CPU_Regs.reg_csPhys.dword = 0x4BD80;
    CPU_Regs.reg_eip = 0x23;
    CPU_Regs.reg_eax.dword = 0x00000E52;
    CPU_Regs.reg_ebx.dword = 0x00002020;
    CPU_Regs.reg_ecx.dword = 0x00007290;
    CPU_Regs.reg_edx.dword = 0x000002E5;
    CPU_Regs.reg_esi.dword = 0x0000E51E;
    CPU_Regs.reg_edi.dword = 0x0000E51E;
    CPU_Regs.reg_ebp.dword = 0x00004BD8;
    CPU_Regs.reg_esp.dword = 0x000001FE;
    CPU_Regs.reg_dsVal.dword = 0x0192;
    CPU_Regs.reg_esVal.dword = 0x4BD8;
    CPU_Regs.reg_fsVal.dword = 0;
    CPU_Regs.reg_gsVal.dword = 0;
    CPU_Regs.reg_ssVal.dword = 0x4BFE;
    CPU_Regs.flags = CPU_Regs.PF | CPU_Regs.SF | CPU_Regs.IF;

    int address = CPU_Regs.reg_csPhys.dword + CPU_Regs.reg_eip;
    Memory.phys_writeb(address, 0x29);
    Memory.phys_writeb(address + 1, 0xC5);
    cpuLog.start(CpuLog.LogType.LONG, 1);
    cpuLog.logCurrentInstruction();

    String line = output.toString().stripTrailing();
    assertThat(line).hasSize(248);
    assertThat(line.substring(0, 14)).isEqualTo("4BD8:00000023 ");
    assertThat(line.substring(14, 70)).startsWith("sub  bp,ax");
    assertThat(line.substring(74, 82)).isEqualTo("00000E52");
    assertThat(line.substring(247, 248)).isEqualTo("1");

    assertThat(output.toString()).isEqualTo(
        "4BD8:00000023 sub  bp,ax" + " ".repeat(56 - "sub  bp,ax".length())
            + "EAX:00000E52 EBX:00002020 ECX:00007290 EDX:000002E5"
            + " ESI:0000E51E EDI:0000E51E EBP:00004BD8 ESP:000001FE"
            + " DS:0192 ES:4BD8 FS:0000 GS:0000 SS:4BFE"
            + " CF:0 ZF:0 SF:1 OF:0 AF:0 PF:1 IF:1\n");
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
