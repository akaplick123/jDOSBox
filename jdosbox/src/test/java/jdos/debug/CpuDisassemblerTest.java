package jdos.debug;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import jdos.cpu.CPU_Regs;
import org.junit.jupiter.api.Test;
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
        arguments("02 C8", 2, "add  cl,al"),
        arguments("03 C3", 2, "add  ax,bx"),
        arguments("05 34 12", 3, "add  ax,1234"),
        arguments("06", 1, "push es"),
        arguments("07", 1, "pop  es"),
        arguments("26 01 1D", 3, "add  es:[di],bx"),
        arguments("2B D8", 2, "sub  bx,ax"),
        arguments("2D 34 12", 3, "sub  ax,1234"),
        arguments("32 C2", 2, "xor  al,dl"),
        arguments("33 C0", 2, "xor  ax,ax"),
        arguments("3C FE", 2, "cmp  al,FE"),
        arguments("40", 1, "inc  ax"),
        arguments("48", 1, "dec  ax"),
        arguments("49", 1, "dec  cx"),
        arguments("52", 1, "push dx"),
        arguments("58", 1, "pop  ax"),
        arguments("5E", 1, "pop  si"),
        arguments("EIP=34;CF=1", "72 F0", 2, "jc   00000026 ($-10)            (up)"),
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
        arguments("FF F1", 2, "push cx"),
        arguments("FF F2", 2, "push dx"),
        arguments("FF F3", 2, "push bx"),
        arguments("FF F5", 2, "push bp"),
        arguments("FF F6", 2, "push si"),
        arguments("FF F7", 2, "push di"),

        // Segment overrides & trailing bytes (ensuring no bleed-over)
        arguments("26 FF 76 FE E8", 4, "push word es:[bp-02]"),
        arguments("3E FF 76 F8 0E", 4, "push word ds:[bp-08]"),
        arguments("2E D8 00", 3, "fadd dword cs:[bx+si]"),
        arguments("2E 8A BF FE FF", 5, "mov  bh,cs:[bx-0002]"),
        arguments("DE E9", 2, "fsubp st1,st0"),
        arguments("F7 D0", 2, "not  ax"),

        // Single-byte & immediate PUSH / NOP
        arguments("73 08", 2, "jnc  0000000A ($+08)            (down)"),
        arguments("EIP=0;ZF=1", "74 08", 2, "je   0000000A ($+08)            (down)"),
        arguments("75 08", 2, "jne  0000000A ($+08)            (down)"),
        arguments("77 08", 2, "ja   0000000A ($+08)            (down)"),
        arguments("0E", 1, "push cs"),
        arguments("9A 34 12 78 56", 5, "call 5678:1234"),
        arguments("50", 1, "push ax"),
        arguments("53", 1, "push bx"),
        arguments("6A 05", 2, "push 0005"),
        arguments("68 34 12", 3, "push 1234"),
        arguments("90", 1, "nop"),
        arguments("91", 1, "xchg cx,ax"),
        arguments("92", 1, "xchg dx,ax"),
        arguments("95", 1, "xchg bp,ax"),
        arguments("97", 1, "xchg di,ax"),

        // ALU, MOV, CMP & LEA
        arguments("05 01 00", 3, "add  ax,0001"),
        arguments("80 D5 20", 3, "adc  ch,20"),
        arguments("80 E3 20", 3, "and  bl,20"),
        arguments("80 F9 20", 3, "cmp  cl,20"),
        arguments("81 C2 34 12", 4, "add  dx,1234"),
        arguments("81 E3 34 12", 4, "and  bx,1234"),
        arguments("83 E6 20", 3, "and  si,0020"),
        arguments("83 F9 20", 3, "cmp  cx,0020"),
        arguments("83 C3 3C", 3, "add  bx,003C"),
        arguments("81 C3 3C 00", 4, "add  bx,003C"),
        arguments("85 DB", 2, "test bx,bx"),
        arguments("86 DF", 2, "xchg bh,bl"),
        arguments("87 D9", 2, "xchg cx,bx"),
        arguments("8A D8", 2, "mov  bl,al"),
        arguments("8B C1", 2, "mov  ax,cx"),
        arguments("8B C7", 2, "mov  ax,di"),
        arguments("8B FE", 2, "mov  di,si"),
        arguments("8C C0", 2, "mov  ax,es"),
        arguments("8C CD", 2, "mov  bp,cs"),
        arguments("8D 9D FE FF", 4, "lea  bx,[di-0002]"),
        arguments("8E C0", 2, "mov  es,ax"),
        arguments("8E D8", 2, "mov  ds,ax"),
        arguments("B4 09", 2, "mov  ah,09"),
        arguments("81 3E ED 29 02 00", 6, "cmp  word [29ED],0002"),
        arguments("8E 46 EA", 3, "mov  es,[bp-16]"),
        arguments("8D 16 02 00", 4, "lea  dx,[0002]"),

        // ALU accumulator immediate
        arguments("04 22", 2, "add  al,22"),
        arguments("A8 20", 2, "test al,20"),
        arguments("D3 E0 D3", 2, "shl  ax,cl"),
        arguments("A1 34 12", 3, "mov  ax,1234"),
        arguments("AA", 1, "stosb"),
        arguments("AB", 1, "stosw"),
        arguments("AC", 1, "lodsb"),
        arguments("AD", 1, "lodsw"),
        arguments("B1 20", 2, "mov  cl,20"),
        arguments("B2 20", 2, "mov  dl,20"),
        arguments("B8 34 12", 3, "mov  ax,1234"),
        arguments("C7 06 34 12 78 56", 6, "mov  word [1234],5678"),
        arguments("CB", 1, "retf"),
        arguments("D1 D3", 2, "rcl  bx,1"),
        arguments("D1 E9", 2, "shr  cx,1"),
        arguments("D3 E6", 2, "shl  si,cl"),
        arguments("D3 EA", 2, "shr  dx,cl"),
        arguments("E2 08", 2, "loop 000A"),
        arguments("E9 34 12", 3, "jmp  00001237 ($+1234)            (down)"),
        arguments("EB 08", 2, "jmp  0000000A ($+08)            (down)"),
        arguments("F3 A4", 2, "repe movsb"),
        arguments("F3 A5", 2, "repe movsw"),
        arguments("FA", 1, "cli"),
        arguments("FB", 1, "sti"),
        arguments("FC", 1, "cld"),
        arguments("FD", 1, "std"),
        arguments("FE C6", 2, "inc  dh"),
        arguments("FE CE", 2, "dec  dh"),
        arguments("E4 60", 2, "in   al,60"),
        arguments("E6 20", 2, "out  20,al"),

        // Short & near jumps (taken vs. not taken)
        arguments("EIP=34;ZF=1", "75 ED", 2, "jne  00000023 ($-13)            (no jmp)"),
        arguments("EIP=34;ZF=0", "75 ED", 2, "jne  00000023 ($-13)            (up)"),
        arguments("EIP=34", "EB ED", 2, "jmp  00000023 ($-13)            (up)"),
        arguments("EIP=100", "0F 85 80 FF", 4, "jne  00000084 ($-80)            (up)"));
  }

  @ParameterizedTest(name = "Known opcode pattern: {0}")
  @MethodSource("knownOpcodePatterns")
  void shouldDecodeEveryKnownOpcodePattern(
      String pattern, String concreteBytes, String expectedDescription) {
    int expectedLength = pattern.split(" ").length;
    int[] bytes = parseHex(concreteBytes);

    assertThat(CpuDisassembler.getInstructionLength(bytes))
        .as("Instruction length for known pattern %s", pattern)
        .isEqualTo(expectedLength);

    String disassembly = CpuDisassembler.disassemble(0, bytes, 0);
    assertThat(disassembly)
        .as("Disassembly for known pattern %s", pattern)
        .isEqualTo(expectedDescription);
  }

  static Stream<Arguments> knownOpcodePatterns() {
    try (var input = CpuDisassemblerTest.class.getResourceAsStream("known-opcode-patterns.txt")) {
      if (input == null) {
        throw new IllegalStateException("Missing known opcode pattern test data");
      }
      return new String(input.readAllBytes(), StandardCharsets.UTF_8)
          .lines()
          .filter(line -> !line.isBlank() && !line.startsWith("#"))
          .map(line -> {
            String[] fields = line.split("\\|", 3);
            if (fields.length != 3) {
              throw new IllegalStateException("Invalid known opcode test row: " + line);
            }
            return Arguments.of(fields[0].trim(), fields[1].trim(), fields[2].trim());
          });
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Test
  void shouldIncludeEveryCatalogPattern() {
    assertThat(knownOpcodePatterns().count()).isEqualTo(1083);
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
