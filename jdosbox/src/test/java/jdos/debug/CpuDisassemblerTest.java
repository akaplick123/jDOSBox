package jdos.debug;

import static org.assertj.core.api.Assertions.assertThat;

import jdos.cpu.CPU_Regs;
import org.junit.jupiter.api.Test;

class CpuDisassemblerTest {

  @Test
  void disassemblerUses16BitPushRegisterName() {
    assertThat(CpuDisassembler.disassemble(0, new int[] {0x53}, 0))
        .isEqualTo("push bx");
  }

  @Test
  void disassemblerPrintsSignExtendedAddImmediate() {
    assertThat(CpuDisassembler.disassemble(0, new int[] {0x83, 0xC3, 0x3C}, 0))
        .isEqualTo("add  bx,003C");
  }

  @Test
  void disassemblerPrintsWordAddImmediate() {
    assertThat(CpuDisassembler.disassemble(0, new int[] {0x81, 0xC3, 0x3C, 0x00}, 0))
        .isEqualTo("add  bx,003C");
  }

  @Test
  void disassemblerPrintsMov9() {
    assertThat(CpuDisassembler.disassemble(0, new int[] {0xB4, 0x09}, 0))
        .isEqualTo("mov  ah,09");
  }

  @Test
  void disassemblerMarksWordMemoryImmediateAndFormatsNegativeDisplacement() {
    assertThat(CpuDisassembler.disassemble(0,
        new int[] {0x81, 0x3E, 0xED, 0x29, 0x02, 0x00}, 0))
        .isEqualTo("cmp  word [29ED],0002");

    assertThat(CpuDisassembler.disassemble(0,
        new int[] {0x8E, 0x46, 0xEA}, 0))
        .isEqualTo("mov  es,[bp-16]");

    assertThat(CpuDisassembler.disassemble(0,
        new int[] {0x8D, 0x16, 0x02, 0x00}, 0))
        .isEqualTo("lea  dx,[0002]");
  }

  @Test
  void disassemblerPrintsTakenAndNotTakenShortJump() {
    assertThat(CpuDisassembler.disassemble(0x34,
        new int[] {0x75, 0xED}, CPU_Regs.ZF))
        .isEqualTo("jne  00000023 ($-13)            (no jmp)");

    assertThat(CpuDisassembler.disassemble(0x34,
        new int[] {0x75, 0xED}, 0))
        .isEqualTo("jne  00000023 ($-13)            (up)");
  }

  @Test
  void disassemblerPrintsUnconditionalShortJump() {
    assertThat(CpuDisassembler.disassemble(0x34,
        new int[] {0xEB, 0xED}, 0))
        .isEqualTo("jmp  00000023 ($-13)            (up)");
  }

  @Test
  void disassemblerPrintsConditionalNearJump() {
    assertThat(CpuDisassembler.disassemble(0x100,
        new int[] {0x0F, 0x85, 0x80, 0xFF}, 0))
        .isEqualTo("jne  00000084 ($-80)            (up)");
  }

  @Test
  void disassemblerReportsModRmInstructionLengthAndRetBoundary() {
    assertThat(CpuDisassembler.getInstructionLength(
        new int[] {0x29, 0xC5, 0x90, 0x90}))
        .isEqualTo(2);
    assertThat(CpuDisassembler.getInstructionLength(
        new int[] {0x8C, 0xDB, 0x90}))
        .isEqualTo(2);
    assertThat(CpuDisassembler.stopsSequentialDisassembly(
        new int[] {0xC3, 0x90}))
        .isTrue();
    assertThat(CpuDisassembler.stopsSequentialDisassembly(
        new int[] {0xE8, 0x00, 0x00, 0x00}))
        .isFalse();
  }
}
