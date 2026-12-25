package jdos.debug;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import jdos.cpu.CPU_Regs;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CpuDisassemblerTest {

  private static final Map<String, Integer> FLAG_BITS = Map.of(
      "CF", CPU_Regs.CF,
      "PF", CPU_Regs.PF,
      "ZF", CPU_Regs.ZF,
      "SF", CPU_Regs.SF,
      "OF", CPU_Regs.OF);

  @ParameterizedTest(name = "{2} -> \"{3}\"")
  @MethodSource("instructionCases")
  void shouldMatchLengthAndDescription(
      String setup, String hexBytes, int expectedLength, String expectedDescription) {
    DisassemblyState state = parseSetup(setup);
    int[] bytes = parseHex(hexBytes);

    assertThat(CpuDisassembler.getInstructionLength(bytes))
        .as("Instruction length for %s", hexBytes)
        .isEqualTo(expectedLength);

    if (state.ip() == 0) {
      assertThat(CpuDisassembler.disassemble(0, bytes, state.flags()))
          .as("Disassembly for %s", hexBytes)
          .isEqualTo(expectedDescription);
    } else {
      assertThat(CpuDisassembler.disassemble(state.ip(), bytes, state.flags()))
          .as("Disassembly for %s at IP=0x%X", hexBytes, state.ip())
          .isEqualTo(expectedDescription);
    }
  }

  static Stream<Arguments> instructionCases() {
    return Stream.of(
        // FF /6 PUSH variants (16-bit DOSBox formatting)
        arguments("FF 30", 2, "push word [bx+si]"),
        arguments("FF 31", 2, "push word [bx+di]"),
        arguments("FF 32", 2, "push word [bp+si]"),
        arguments("FF 33", 2, "push word [bp+di]"),
        arguments("FF 34", 2, "push word [si]"),
        arguments("FF 35", 2, "push word [di]"),
        arguments("FF 36 00 12", 4, "push word [1200]"),
        arguments("FF 37", 2, "push word [bx]"),
        arguments("FF 76 F6", 3, "push word [bp-0A]"),
        arguments("FF 76 F8", 3, "push word [bp-08]"),
        arguments("FF 76 FA", 3, "push word [bp-06]"),
        arguments("FF 76 FE", 3, "push word [bp-02]"),
        arguments("FF 77 FE", 3, "push word [bx-02]"),
        arguments("FF B6 FE FF", 4, "push word [bp-0002]"),
        arguments("FF F0", 2, "push ax"),
        arguments("FF F4", 2, "push sp"),

        // Segment overrides & trailing bytes (ensuring no bleed-over)
        arguments("26 FF 76 FE E8", 4, "push word es:[bp-02]"),
        arguments("3E FF 76 F8 0E", 4, "push word ds:[bp-08]"),
        arguments("2E D8 00", 3, "fadd dword cs:[bx+si]"),

        // Single-byte & immediate PUSH / NOP
        arguments("0E", 1, "push cs"),
        arguments("9A 34 12 78 56", 5, "call 5678:1234"),
        arguments("50", 1, "push ax"),
        arguments("53", 1, "push bx"),
        arguments("6A 05", 2, "push 0005"),
        arguments("68 34 12", 3, "push 1234"),
        arguments("90", 1, "nop"),

        // ALU, MOV, CMP & LEA
        arguments("83 C3 3C", 3, "add  bx,003C"),
        arguments("81 C3 3C 00", 4, "add  bx,003C"),
        arguments("B4 09", 2, "mov  ah,09"),
        arguments("81 3E ED 29 02 00", 6, "cmp  word [29ED],0002"),
        arguments("8E 46 EA", 3, "mov  es,[bp-16]"),
        arguments("8D 16 02 00", 4, "lea  dx,[0002]"),

        // ALU accumulator immediate
        arguments("04 22", 2, "add  al,22"),
        arguments("A8 20", 2, "test al,20"),
        arguments("D3 E0 D3", 2, "shl  ax,cl"),

        // Short & near jumps (taken vs. not taken)
        arguments("EIP=34;ZF=1", "75 ED", 2, "jne  00000023 ($-13)            (no jmp)"),
        arguments("EIP=34;ZF=0", "75 ED", 2, "jne  00000023 ($-13)            (up)"),
        arguments("EIP=34", "EB ED", 2, "jmp  00000023 ($-13)            (up)"),
        arguments("EIP=100", "0F 85 80 FF", 4, "jne  00000084 ($-80)            (up)"));
  }

  private static Arguments arguments(String hexBytes, int expectedLength,
      String expectedDescription) {
    return arguments("", hexBytes, expectedLength, expectedDescription);
  }

  private static Arguments arguments(String setup, String hexBytes, int expectedLength,
      String expectedDescription) {
    return Arguments.of(setup, hexBytes, expectedLength, expectedDescription);
  }

  private static DisassemblyState parseSetup(String setup) {
    int ip = 0;
    int flags = 0;
    if (setup == null || setup.isBlank()) {
      return new DisassemblyState(ip, flags);
    }

    for (String assignment : setup.split(";")) {
      String[] parts = assignment.trim().split("=", 2);
      if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
        throw new IllegalArgumentException("Invalid disassembler setup: " + assignment);
      }

      String name = parts[0].trim().toUpperCase(Locale.ROOT);
      String value = parts[1].trim();
      if (name.equals("EIP")) {
        String hexValue = value.startsWith("0x") ? value.substring(2) : value;
        ip = Integer.parseUnsignedInt(hexValue, 16);
      } else {
        Integer flagBit = FLAG_BITS.get(name);
        if (flagBit == null) {
          throw new IllegalArgumentException("Unsupported disassembler state: " + name);
        }
        int enabled = Integer.parseInt(value);
        if (enabled != 0 && enabled != 1) {
          throw new IllegalArgumentException("Flag value must be 0 or 1: " + assignment);
        }
        flags = enabled == 1 ? flags | flagBit : flags & ~flagBit;
      }
    }
    return new DisassemblyState(ip, flags);
  }

  private record DisassemblyState(int ip, int flags) {

  }

  private static int[] parseHex(String hex) {
    byte[] raw = HexFormat.ofDelimiter(" ").parseHex(hex);
    int[] result = new int[16];
    for (int i = 0; i < raw.length; i++) {
      result[i] = raw[i] & 0xFF;
    }
    return result;
  }
}
