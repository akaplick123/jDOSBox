package jdos.debug;

import java.util.Locale;

public final class CpuDisassembler {
  private static final String[] GENERAL_8 = {
      "al", "cl", "dl", "bl", "ah", "ch", "dh", "bh"
  };
  private static final String[] GENERAL_16 = {
      "ax", "cx", "dx", "bx", "sp", "bp", "si", "di"
  };
  private static final String[] SEGMENT = {
      "es", "cs", "ss", "ds", "fs", "gs", "?", "?"
  };
  private static final String[] MEMORY_16 = {
      "bx+si", "bx+di", "bp+si", "bp+di", "si", "di", "bp", "bx"
  };

  private static final String[] PRIMARY = {
      "add %Eb,%Gb", "add %Ev,%Gv", "add %Gb,%Eb", "add %Gv,%Ev",
      "add al,%Ib", "add %eax,%Iv", "push es", "pop es",
      "or %Eb,%Gb", "or %Ev,%Gv", "or %Gb,%Eb", "or %Gv,%Ev",
      "or al,%Ib", "or %eax,%Iv", "push cs", "%2",
      "adc %Eb,%Gb", "adc %Ev,%Gv", "adc %Gb,%Eb", "adc %Gv,%Ev",
      "adc al,%Ib", "adc %eax,%Iv", "push ss", "pop ss",
      "sbb %Eb,%Gb", "sbb %Ev,%Gv", "sbb %Gb,%Eb", "sbb %Gv,%Ev",
      "sbb al,%Ib", "sbb %eax,%Iv", "push ds", "pop ds",
      "and %Eb,%Gb", "and %Ev,%Gv", "and %Gb,%Eb", "and %Gv,%Ev",
      "and al,%Ib", "and %eax,%Iv", "%pe", "daa",
      "sub %Eb,%Gb", "sub %Ev,%Gv", "sub %Gb,%Eb", "sub %Gv,%Ev",
      "sub al,%Ib", "sub %eax,%Iv", "%pc", "das",
      "xor %Eb,%Gb", "xor %Ev,%Gv", "xor %Gb,%Eb", "xor %Gv,%Ev",
      "xor al,%Ib", "xor %eax,%Iv", "%ps", "aaa",
      "cmp %Eb,%Gb", "cmp %Ev,%Gv", "cmp %Gb,%Eb", "cmp %Gv,%Ev",
      "cmp al,%Ib", "cmp %eax,%Iv", "%pd", "aas",
      "inc eax", "inc ecx", "inc edx", "inc ebx", "inc esp", "inc ebp", "inc esi", "inc edi",
      "dec eax", "dec ecx", "dec edx", "dec ebx", "dec esp", "dec ebp", "dec esi", "dec edi",
      "push eax", "push ecx", "push edx", "push ebx", "push esp", "push ebp", "push esi", "push edi",
      "pop eax", "pop ecx", "pop edx", "pop ebx", "pop esp", "pop ebp", "pop esi", "pop edi",
      "pusha", "popa", "bound %Gv,%Ma", "arpl %Ew,%Rw",
      "fs:", "gs:", "word", "word",
      "push %Iv", "imul %Gv,%Ev,%Iv", "push %Ix", "imul %Gv,%Ev,%Ib",
      "insb", "insw", "outsb", "outsw",
      "jo %Jb", "jno %Jb", "jc %Jb", "jnc %Jb",
      "je %Jb", "jne %Jb", "jbe %Jb", "ja %Jb",
      "js %Jb", "jns %Jb", "jpe %Jb", "jpo %Jb",
      "jl %Jb", "jge %Jb", "jle %Jb", "jg %Jb",
      "%g0 %Eb,%Ib", "%g0 %Ev,%Iv", "%g0 %Eb,%Ib", "%g0 %Ev,%Ix",
      "test %Eb,%Gb", "test %Ev,%Gv", "xchg %Eb,%Gb", "xchg %Ev,%Gv",
      "mov %Eb,%Gb", "mov %Ev,%Gv", "mov %Gb,%Eb", "mov %Gv,%Ev",
      "mov %Ew,%Sw", "lea %Gv,%M ", "mov %Sw,%Ew", "pop %Ev",
      "nop", "xchg ecx,eax", "xchg edx,eax", "xchg ebx,eax",
      "xchg esp,eax", "xchg ebp,eax", "xchg esi,eax", "xchg edi,eax",
      "cbw", "cwd", "call %Ap", "fwait",
      "pushf", "popf", "sahf", "lahf",
      "mov al,%Oc", "mov eax,%Ov", "mov %Oc,al", "mov %Ov,eax",
      "movsb", "movsw", "cmpsb", "cmpsw",
      "test al,%Ib", "test eax,%Iv", "stosb", "stosw",
      "lodsb", "lodsw", "scasb", "scasw",
      "mov al,%Ib", "mov cl,%Ib", "mov dl,%Ib", "mov bl,%Ib",
      "mov ah,%Ib", "mov ch,%Ib", "mov dh,%Ib", "mov bh,%Ib",
      "mov eax,%Iv", "mov ecx,%Iv", "mov edx,%Iv", "mov ebx,%Iv",
      "mov esp,%Iv", "mov ebp,%Iv", "mov esi,%Iv", "mov edi,%Iv",
      "%g1 %Eb,%Ib", "%g1 %Ev,%Ib", "ret %Iw", "ret",
      "les %Gv,%Mp", "lds %Gv,%Mp", "mov %Eb,%Ib", "mov %Ev,%Iv",
      "enter %Iw,%Ib", "leave", "retf %Iw", "retf",
      "int 03", "int %Ib", "into", "iret",
      "%g1 %Eb,1", "%g1 %Ev,1", "%g1 %Eb,cl", "%g1 %Ev,cl",
      "aam ; %Ib", "aad ; %Ib", "setalc", "xlat",
      "%f0", "%f1", "%f2", "%f3", "%f4", "%f5", "%f6", "%f7",
      "loopne %Jb", "loope %Jb", "loop %Jb", "jcxz %Jb",
      "in al,%Ib", "in eax,%Ib", "out %Ib,al", "out %Ib,eax",
      "call %Jv", "jmp %Jv", "jmp %Ap", "jmp %Ks%Jb",
      "in al,dx", "in eax,dx", "out dx,al", "out dx,eax",
      "lock", "icebp", "repne", "repe",
      "hlt", "cmc", "%g2", "%g2",
      "clc", "stc", "cli", "sti",
      "cld", "std", "%g4", "%g4"
  };

  private static final String[] SECOND = {
      "%g5", "%g6", "lar %Gv,%Ew", "lsl %Gv,%Ew", null, "loadall", "clts", "loadall",
      "invd", "wbinvd", null, "ud2", null, null, null, null,
      "mov %Eb,%Gb", "mov %Ev,%Gv", "mov %Gb,%Eb", "mov %Gv,%Ev",
      null, null, null, null, null, null, null, null, null, null, null, null,
      "mov %Rd,%Cd", "mov %Rd,%Dd", "mov %Cd,%Rd", "mov %Dd,%Rd",
      "mov %Rd,%Td", null, "mov %Td,%Rd", null,
      null, null, null, null, null, null, null, null,
      null, null, null, null, null, null, null, null,
      null, "rdtsc", null, null, null, null, null, null,
      null, null, null, null, null, null, null, null,
      null, null, null, null, null, null, null, null,
      null, null, null, null, null, null, null, null,
      null, null, null, null, null, null, null, null,
      null, null, null, null, null, null, null, null,
      "jo %Jv", "jno %Jv", "jb %Jv", "jnb %Jv",
      "jz %Jv", "jnz %Jv", "jbe %Jv", "ja %Jv",
      "js %Jv", "jns %Jv", "jp %Jv", "jnp %Jv",
      "jl %Jv", "jge %Jv", "jle %Jv", "jg %Jv",
      "seto %Eb", "setno %Eb", "setc %Eb", "setnc %Eb",
      "setz %Eb", "setnz %Eb", "setbe %Eb", "setnbe %Eb",
      "sets %Eb", "setns %Eb", "setp %Eb", "setnp %Eb",
      "setl %Eb", "setge %Eb", "setle %Eb", "setg %Eb",
      "push fs", "pop fs", "cpuid", "bt %Ev,%Gv",
      "shld %Ev,%Gv,%Ib", "shld %Ev,%Gv,cl", null, null,
      "push gs", "pop gs", null, "bts %Ev,%Gv",
      "shrd %Ev,%Gv,%Ib", "shrd %Ev,%Gv,cl", null, "imul %Gv,%Ev",
      "cmpxchg %Eb,%Gb", "cmpxchg %Ev,%Gv", "lss %Mp", "btr %Ev,%Gv",
      "lfs %Mp", "lgs %Mp", "movzx %Gv,%Eb", "movzx %Gv,%Ew",
      null, null, "%g7 %Ev,%Ib", "btc %Ev,%Gv",
      "bsf %Gv,%Ev", "bsr %Gv,%Ev", "movsx %Gv,%Eb", "movsx %Gv,%Ew",
      "xadd %Eb,%Gb", "xadd %Ev,%Gv", null, null,
      null, null, null, null,
      "bswap eax", "bswap ecx", "bswap edx", "bswap ebx",
      "bswap esp", "bswap ebp", "bswap esi", "bswap edi",
      null, null, null, null, null, null, null, null,
      null, null, null, null, null, null, null, null,
      null, null, null, null, null, null, null, null,
      null, null, null, null, null, null, null, null,
      null, null, null, null, null, null, null, null,
      null, null, null, null, null, null, null, null,
      null, null, null, null, null, null, null, null,
      null, null, null, null, null, null, null, null,
      null, null, null, null, null, null, null, null
  };

  private static final String[][] GROUPS = {
      {"add", "or", "adc", "sbb", "and", "sub", "xor", "cmp"},
      {"rol", "ror", "rcl", "rcr", "shl", "shr", "shl", "sar"},
      {"test", "test", "not", "neg", "mul", "imul", "div", "idiv"},
      {"inc", "dec", null, null, null, null, null, "callback"},
      {"inc", "dec", "call", "call far", "jmp", "jmp far", "push", null},
      {"sldt", "str", "lldt", "ltr", "verr", "verw", null, null},
      {"sgdt", "sidt", "lgdt", "lidt", "smsw", null, "lmsw", "invlpg"},
      {null, null, null, null, "bt", "bts", "btr", "btc"}
  };

  private CpuDisassembler() {}

  public static int getInstructionLength(int[] bytes) {
    if (bytes == null || bytes.length == 0 || bytes[0] < 0) {
      return 1;
    }

    int index = 0;
    while (index < bytes.length && isPrefix(bytes[index])) {
      index++;
    }
    if (index >= bytes.length) {
      return Math.max(1, index);
    }

    int opcode = bytes[index];
    if (opcode == 0x0F) {
      if (index + 1 >= bytes.length) {
        return index + 2;
      }
      opcode = bytes[index + 1];
      int operandIndex = index + 2;
      if (opcode >= 0x80 && opcode <= 0x8F) {
        return operandIndex + 2;
      }
      if (opcode >= 0x40 && opcode <= 0x4F) {
        return operandIndex + 4;
      }
      if (opcode >= 0x20 && opcode <= 0x25) {
        return operandIndex + 2;
      }
    } else {
      int operandIndex = index + 1;
      if (opcode <= 0x3F && (opcode & 0x07) == 0x04) {
        return operandIndex + 1;
      }
      if (opcode <= 0x3F && (opcode & 0x07) == 0x05) {
        return operandIndex + 2;
      }
      if ((opcode >= 0x70 && opcode <= 0x7F)
          || opcode == 0xE0 || opcode == 0xE1
          || opcode == 0xE2 || opcode == 0xE3
          || opcode == 0xEB) {
        return operandIndex + 1;
      }
      if (opcode == 0x9A || opcode == 0xE8 || opcode == 0xE9 || opcode == 0xEA
          || opcode == 0xC2 || opcode == 0xC8
          || opcode == 0xCA) {
        if (opcode == 0x9A || opcode == 0xEA) {
          return operandIndex + 4;
        }
        if (opcode == 0xC8) {
          return operandIndex + 3;
        }
        if (opcode == 0xC2 || opcode == 0xCA) {
          return operandIndex + 2;
        }
        return operandIndex + 2;
      }
      if (opcode >= 0xA0 && opcode <= 0xA3) {
        return operandIndex + 2;
      }
      if (opcode == 0xA8) {
        return operandIndex + 1;
      }
      if (opcode == 0xA9) {
        return operandIndex + 2;
      }
      if (opcode >= 0xD8 && opcode <= 0xDF) {
        int modrmIndex = operandIndex;
        if (modrmIndex >= bytes.length || bytes[modrmIndex] < 0) {
          return modrmIndex + 1;
        }
        int modrm = bytes[modrmIndex];
        int mod = (modrm >>> 6) & 3;
        int rm = modrm & 7;
        int length = modrmIndex + 1;
        if (mod == 0 && rm == 6) {
          length += 2;
        } else if (mod == 1) {
          length += 1;
        } else if (mod == 2) {
          length += 2;
        }
        return length;
      }
      if (opcode >= 0xB0 && opcode <= 0xB7) {
        return operandIndex + 1;
      }
      if (opcode >= 0xB8 && opcode <= 0xBF) {
        return operandIndex + 2;
      }
      if (opcode == 0x68) {
        return operandIndex + 2;
      }
      if (opcode == 0x6A) {
        return operandIndex + 1;
      }
      if (opcode == 0x06 || opcode == 0x07 || opcode == 0x0E
          || opcode == 0x16 || opcode == 0x17 || opcode == 0x1E
          || opcode == 0x1F) {
        return operandIndex;
      }
      if (opcode == 0xC3 || opcode == 0xCB || opcode == 0xCF
          || opcode == 0xC9 || opcode == 0xCE || opcode == 0xF4
          || opcode == 0xF5 || opcode == 0xFA || opcode == 0xFB
          || opcode == 0xFC || opcode == 0xFD || opcode == 0x98
          || opcode == 0x99 || opcode == 0x9C || opcode == 0x9D
          || opcode == 0x9E || opcode == 0x9F) {
        return operandIndex;
      }
      if (opcode >= 0x40 && opcode <= 0x5F) {
        return operandIndex;
      }
      if (opcode == 0xCD) {
        return operandIndex + 1;
      }
      if (opcode == 0xD4 || opcode == 0xD5) {
        return operandIndex + 1;
      }
      if (opcode == 0xE4 || opcode == 0xE5 || opcode == 0xE6
          || opcode == 0xE7 || opcode == 0xEC || opcode == 0xED
          || opcode == 0xEE || opcode == 0xEF) {
        return operandIndex + (opcode == 0xE4 || opcode == 0xE5
            || opcode == 0xE6 || opcode == 0xE7 ? 1 : 0);
      }

      if ((opcode >= 0x80 && opcode <= 0x83)
          || opcode == 0xC0 || opcode == 0xC1 || opcode == 0xD0
          || opcode == 0xD1 || opcode == 0xD2 || opcode == 0xD3
          || opcode == 0xF6 || opcode == 0xF7 || opcode == 0xFE
          || opcode == 0xFF) {
        int modrmIndex = operandIndex;
        if (modrmIndex >= bytes.length || bytes[modrmIndex] < 0) {
          return modrmIndex + 1;
        }
        int modrm = bytes[modrmIndex];
        int mod = (modrm >>> 6) & 3;
        int rm = modrm & 7;
        int length = modrmIndex + 1;
        if (mod == 3) {
          length = modrmIndex + 1;
        } else if (mod == 0 && rm == 6) {
          length = modrmIndex + 3;
        } else if (mod == 1) {
          length = modrmIndex + 2;
        } else if (mod == 2) {
          length = modrmIndex + 3;
        }

        if (opcode == 0x81 || opcode == 0x83) {
          length += opcode == 0x81 ? 2 : 1;
        } else if (opcode >= 0x80 && opcode <= 0x82) {
          length += 1;
        } else if ((opcode == 0xF6 || opcode == 0xF7) && ((modrm >>> 3) & 7) <= 1) {
          length += opcode == 0xF6 ? 1 : 2;
        } else if (opcode == 0xC0 || opcode == 0xC1
            || opcode == 0xD0 || opcode == 0xD1
            || opcode == 0xD2 || opcode == 0xD3
            || opcode == 0xFE) {
          length += opcode == 0xC0 || opcode == 0xC1 ? 1 : 0;
        }
        return length;
      }

      if ((opcode < 0x40 && (opcode & 7) <= 3)
          || (opcode >= 0x84 && opcode <= 0x8F)
          || opcode == 0xC4 || opcode == 0xC5
          || opcode == 0xC6 || opcode == 0xC7
          || opcode == 0x62 || opcode == 0x63
          || opcode == 0x69 || opcode == 0x6B) {
        int modrmIndex = operandIndex;
        if (modrmIndex >= bytes.length || bytes[modrmIndex] < 0) {
          return modrmIndex + 1;
        }
        int modrm = bytes[modrmIndex];
        int mod = (modrm >>> 6) & 3;
        int rm = modrm & 7;
        int length = modrmIndex + 1;
        if (mod == 0 && rm == 6) {
          length += 2;
        } else if (mod == 1) {
          length += 1;
        } else if (mod == 2) {
          length += 2;
        }
        if (opcode == 0xC6) {
          length += 1;
        } else if (opcode == 0xC7) {
          length += 2;
        }
        return length;
      }
    }
    return index + 1;
  }

  public static boolean stopsSequentialDisassembly(int[] bytes) {
    if (bytes == null || bytes.length == 0 || bytes[0] < 0) {
      return true;
    }
    int index = 0;
    while (index < bytes.length && isPrefix(bytes[index])) {
      index++;
    }
    if (index >= bytes.length) {
      return false;
    }

    int opcode = bytes[index];
    if (opcode == 0xC2 || opcode == 0xC3 || opcode == 0xCA
        || opcode == 0xCB || opcode == 0xCF
        || opcode == 0xE3 || opcode == 0xF4) {
      return true;
    }
    if (opcode == 0xE9 || opcode == 0xEB || opcode == 0xEA) {
      return true;
    }
    if (opcode == 0xFF && index + 1 < bytes.length) {
      int modrm = bytes[index + 1];
      int reg = (modrm >>> 3) & 7;
      if (reg == 4 || reg == 5) {
        return true;
      }
    }
    return false;
  }

  public static String disassemble(int offset, int[] bytes, int flags) {
    return disassemble(offset, bytes, flags, false);
  }

  public static String disassemble(int offset, int[] bytes, int flags, boolean bit32) {
    if (bytes == null || bytes.length == 0 || bytes[0] < 0) {
      return "??";
    }

    int index = 0;
    String prefix = null;
    while (index < bytes.length && isPrefix(bytes[index])) {
      prefix = prefixName(bytes[index]);
      index++;
    }
    if (index >= bytes.length || bytes[index] < 0) {
      return prefix == null ? "??" : prefix;
    }

    int opcode = bytes[index];
    String jump = formatJumpOpcode(opcode, bytes, index + 1, offset, flags);
    if (jump != null) {
      if (prefix != null) {
        return prefix + " " + jump;
      }
      return jump;
    }

    String template;
    int operandIndex = index + 1;
    if (opcode == 0x0F && operandIndex < bytes.length) {
      int secondOpcode = bytes[operandIndex];
      template = secondOpcode >= 0 && secondOpcode < SECOND.length
          ? SECOND[secondOpcode] : null;
      operandIndex++;
    } else {
      template = PRIMARY[opcode];
    }

    if (template == null) {
      return prefix == null
          ? String.format(Locale.ROOT, "db %02X", opcode)
          : prefix + String.format(Locale.ROOT, " db %02X", opcode);
    }

    String result = formatTemplate(template, bytes, operandIndex, offset, flags, bit32);
    if (prefix != null) {
      if (prefix.endsWith(":") && result.contains("[")) {
        result = result.replace("[", prefix + "[");
      } else {
        result = prefix + " " + result;
      }
    }
    return normalizeInstructionSpacing(result);
  }

  private static String formatJumpOpcode(int opcode, int[] bytes, int operandIndex,
      int offset, int flags) {
    if (opcode == 0xEB) {
      if (operandIndex >= bytes.length || bytes[operandIndex] < 0) {
        return "jmp ????";
      }
      int displacement = (byte) bytes[operandIndex];
      int target = (offset + 2 + displacement) & 0xFFFF;
      int relative = target - (offset + 2);
      String direction = relative < 0 ? "up" : "down";
      return formatBranch("jmp", target, relative, direction);
    }

    if (opcode == 0xE9) {
      if (operandIndex + 1 >= bytes.length) {
        return "jmp ????";
      }
      int low = bytes[operandIndex] & 0xFF;
      int high = bytes[operandIndex + 1] & 0xFF;
      int displacement = (short) (low | high << 8);
      int target = (offset + 3 + displacement) & 0xFFFF;
      int relative = target - (offset + 3);
      String direction = relative < 0 ? "up" : "down";
      return formatBranch("jmp", target, relative, direction);
    }

    if (opcode >= 0x70 && opcode <= 0x7F) {
      String[] names = {
          "jo", "jno", "jc", "jnc", "je", "jne", "jbe", "ja",
          "js", "jns", "jp", "jnp", "jl", "jnge", "jle", "jnle"
      };
      if (operandIndex >= bytes.length || bytes[operandIndex] < 0) {
        return names[opcode - 0x70] + " ????";
      }
      int displacement = (byte) bytes[operandIndex];
      int target = (offset + 2 + displacement) & 0xFFFF;
      boolean jumped = switch (opcode) {
        case 0x70 -> (flags & 0x800) != 0;
        case 0x71 -> (flags & 0x800) == 0;
        case 0x72 -> (flags & 0x1) != 0;
        case 0x73 -> (flags & 0x1) == 0;
        case 0x74 -> (flags & 0x40) != 0;
        case 0x75 -> (flags & 0x40) == 0;
        case 0x76 -> (flags & 0x40) != 0 || (flags & 0x1) != 0;
        case 0x77 -> (flags & 0x40) == 0 && (flags & 0x1) == 0;
        case 0x78 -> (flags & 0x80) != 0;
        case 0x79 -> (flags & 0x80) == 0;
        case 0x7A -> (flags & 0x4) != 0;
        case 0x7B -> (flags & 0x4) == 0;
        case 0x7C -> ((flags & 0x80) != 0) != ((flags & 0x800) != 0);
        case 0x7D -> ((flags & 0x80) != 0) == ((flags & 0x800) != 0);
        case 0x7E -> (flags & 0x40) != 0
            || (((flags & 0x80) != 0) != ((flags & 0x800) != 0));
        case 0x7F -> (flags & 0x40) == 0
            && (((flags & 0x80) != 0) == ((flags & 0x800) != 0));
        default -> false;
      };
      int relative = target - (offset + 2);
      String status = jumped
          ? relative < 0 ? "up" : "down"
          : "no jmp";
      return formatBranch(names[opcode - 0x70], target, relative, status);
    }

    if (opcode == 0x0F && operandIndex < bytes.length
        && bytes[operandIndex] >= 0x80 && bytes[operandIndex] <= 0x8F) {
      int second = bytes[operandIndex];
      String[] names = {
          "jo", "jno", "jb", "jnb", "je", "jne", "jbe", "ja",
          "js", "jns", "jp", "jnp", "jl", "jge", "jle", "jg"
      };
      int displacementIndex = operandIndex + 1;
      if (displacementIndex + 1 >= bytes.length) {
        return names[second - 0x80] + " ????";
      }
      int low = bytes[displacementIndex] & 0xFF;
      int high = bytes[displacementIndex + 1] & 0xFF;
      int displacement = (short) (low | high << 8);
      int target = (offset + 4 + displacement) & 0xFFFF;
      int relative = target - (offset + 4);
      String status = relative < 0 ? "up" : "down";
      return formatBranch(names[second - 0x80], target, relative, status);
    }

    return null;
  }

  private static String formatBranch(String mnemonic, int target, int relative,
      String status) {
    String relativeText;
    if (relative == 0) {
      relativeText = "$+0";
    } else if (relative > 0) {
      relativeText = String.format(Locale.ROOT, "$+%02X", relative);
    } else {
      relativeText = String.format(Locale.ROOT, "$-%02X", -relative);
    }
    int spaces = Math.max(1, 5 - mnemonic.length());
    return String.format(Locale.ROOT, "%s%s%08X (%s)            (%s)",
        mnemonic, " ".repeat(spaces), target, relativeText, status);
  }

  private static String normalizeInstructionSpacing(String instruction) {
    int operandSeparator = instruction.indexOf(' ');
    if (operandSeparator < 0) {
      return instruction;
    }
    String mnemonic = instruction.substring(0, operandSeparator);
    String operand = instruction.substring(operandSeparator).trim();
    if (operand.isEmpty()) {
      return instruction.trim();
    }
    if (mnemonic.endsWith(":")) {
      return mnemonic + " " + operand;
    }
    int spaces = Math.max(1, 5 - mnemonic.length());
    return mnemonic + " ".repeat(spaces) + operand;
  }

  private static boolean isPrefix(int opcode) {
    return opcode == 0x26 || opcode == 0x2E || opcode == 0x36 || opcode == 0x3E
        || opcode == 0x64 || opcode == 0x65 || opcode == 0x66 || opcode == 0x67
        || opcode == 0xF0 || opcode == 0xF2 || opcode == 0xF3;
  }

  private static String prefixName(int opcode) {
    return switch (opcode) {
      case 0x26 -> "es:";
      case 0x2E -> "cs:";
      case 0x36 -> "ss:";
      case 0x3E -> "ds:";
      case 0x64 -> "fs:";
      case 0x65 -> "gs:";
      case 0x66 -> "size";
      case 0x67 -> "addr";
      case 0xF0 -> "lock";
      case 0xF2 -> "repne";
      case 0xF3 -> "repe";
      default -> "??";
    };
  }

  private static String formatTemplate(String template, int[] bytes, int operandIndex,
      int offset, int flags, boolean bit32) {
    if (template.equals("mov %Ev,%Iv")) {
      int modrm = operandIndex < bytes.length ? bytes[operandIndex] : -1;
      if (modrm >= 0) {
        int immediateIndex = operandIndex + 1 + modRmDisplacementLength(modrm);
        String operand = formatModRm(bytes, operandIndex, false);
        String immediate = readWord(bytes, immediateIndex);
        return "mov " + (isWordMemoryOperand(modrm, "") ? "word " : "")
            + operand + "," + immediate;
      }
    }

    if (template.startsWith("%f")) {
      int escape = template.charAt(2) - '0';
      if (operandIndex >= bytes.length || bytes[operandIndex] < 0) {
        return "db " + String.format(Locale.ROOT, "%02X", escape + 0xD8);
      }
      int modrm = bytes[operandIndex];
      int mod = (modrm >>> 6) & 3;
      int rm = modrm & 7;
      int reg = (modrm >>> 3) & 7;
      if (mod == 3) {
        return formatFpuRegister(escape, modrm);
      }
      String[] operations = {
          "fadd", "fmul", "fcom", "fcomp", "fsub", "fsubr", "fdiv", "fdivr"
      };
      String operand = formatMemory(bytes, operandIndex + 1, mod, rm);
      return operations[reg] + " dword " + operand;
    }

    if (template.startsWith("%g")) {
      int group = template.charAt(2) - '0';
      int modrmIndex = operandIndex;
      if (modrmIndex >= bytes.length || bytes[modrmIndex] < 0) {
        return template.substring(4).trim();
      }
      int modrm = bytes[modrmIndex];
      int reg = (modrm >>> 3) & 7;
      int immediateIndex = modrmIndex + 1 + modRmDisplacementLength(modrm);
      String mnemonic = GROUPS[group][reg];
      if (mnemonic == null) {
        return "db " + String.format(Locale.ROOT, "%02X", bytes[0]);
      }

      String remainder = template.length() > 3 ? template.substring(3).trim() : "";
      if (group == 4) {
        boolean farPointer = reg == 3 || reg == 5;
        boolean byteSize = bytes[operandIndex - 1] == 0xFE;
        String operand = formatModRm(bytes, modrmIndex, byteSize);
        if (isWordMemoryOperand(modrm, "")) {
          operand = (farPointer ? "dword " : "word ") + operand;
        }
        return mnemonic + " " + operand;
      }
      if (group == 2) {
        boolean byteSize = bytes[operandIndex - 1] == 0xF6;
        String operand = formatModRm(bytes, modrmIndex, byteSize);
        if (((modrm >>> 6) & 3) != 3) {
          operand = (byteSize ? "byte " : "word ") + operand;
        }
        if (reg <= 1) {
          int immediate = byteSize
              ? immediateIndex < bytes.length ? bytes[immediateIndex] & 0xFF : 0
              : readWordValue(bytes, immediateIndex);
          return mnemonic + " " + operand + ","
              + String.format(Locale.ROOT, byteSize ? "%02X" : "%04X", immediate);
        }
        return mnemonic + " " + operand;
      }
      if (remainder.contains("%Ix")) {
        int immediate = immediateIndex < bytes.length ? (byte) bytes[immediateIndex] : 0;
        int immediate16 = immediate & 0xFFFF;
        String operand = formatModRm(bytes, modrmIndex, remainder.contains("%Eb"));
        if (isWordMemoryOperand(modrm, remainder)) {
          operand = (bit32 ? "dword " : "word ") + operand;
        }
        return mnemonic + " " + operand
            + String.format(Locale.ROOT, ",%04X", immediate16);
      }
      if (remainder.contains("%Iv")) {
        int low = immediateIndex < bytes.length ? bytes[immediateIndex] & 0xFF : 0;
        int high = immediateIndex + 1 < bytes.length
            ? bytes[immediateIndex + 1] & 0xFF : 0;
        String operand = formatModRm(bytes, modrmIndex, remainder.contains("%Eb"));
        if (isWordMemoryOperand(modrm, remainder)) {
          operand = (bit32 ? "dword " : "word ") + operand;
        }
        return mnemonic + " " + operand
            + String.format(Locale.ROOT, ",%04X", low | high << 8);
      }
      if (remainder.contains("%Ib")) {
        int immediate = immediateIndex < bytes.length ? bytes[immediateIndex] & 0xFF : 0;
        boolean byteSize = remainder.contains("%Eb");
        String operand = formatModRm(bytes, modrmIndex, byteSize);
        if (isWordMemoryOperand(modrm, remainder)) {
          operand = (bit32 ? "dword " : "word ") + operand;
        }
        return mnemonic + " " + operand
            + String.format(Locale.ROOT, ",%02X", immediate);
      }
      if (remainder.contains("%Eb") || remainder.contains("%Ev")) {
        String operand = formatModRm(bytes, modrmIndex, remainder.contains("%Eb"));
        String count = remainder.endsWith(",cl") ? ",cl"
            : remainder.endsWith(",1") ? ",1" : "";
        return mnemonic + " " + operand + count;
      }
      return mnemonic;
    }

    String result = template;
    result = replaceBranches(result, bytes, operandIndex, offset, flags);
    result = replaceGeneralRegisterNames(result, bit32);
    result = replaceModRmPlaceholders(result, bytes, operandIndex);
    result = replaceImmediates(result, bytes, operandIndex);
    result = result.replace("%2", "two-byte");
    result = result.replaceAll("%[A-Za-z][A-Za-z0-9]*", "");
    return result.trim();
  }

  private static String formatFpuRegister(int escape, int modrm) {
    int reg = (modrm >>> 3) & 7;
    int rm = modrm & 7;
    return switch (escape) {
      case 0 -> {
        String[] operations = {
            "fadd", "fmul", "fcom", "fcomp", "fsub", "fsubr", "fdiv", "fdivr"
        };
        yield operations[reg] + " st0,st" + rm;
      }
      case 1 -> formatFpuD9(modrm, rm);
      case 2 -> modrm == 0xE9 ? "fucompp" : "fpu";
      case 3 -> modrm == 0xE3 ? "fninit" : "fpu";
      case 4 -> {
        String[] operations = {
            "fadd", "fmul", "fcom", "fcomp", "fsubr", "fsub", "fdivr", "fdiv"
        };
        yield operations[reg] + " st" + rm + ",st0";
      }
      case 5 -> {
        String[] operations = {
            "ffree", "fpu", "fst", "fstp", "fucom", "fucomp", "fpu", "fpu"
        };
        yield operations[reg] + (reg == 1 || reg >= 6 ? "" : " st" + rm);
      }
      case 6 -> {
        String[] operations = {
            "faddp", "fmulp", "fpu", "fpu", "fsubrp", "fsubp", "fdivrp", "fdivp"
        };
        yield operations[reg] + (reg == 2 || reg == 3 ? "" : " st" + rm + ",st0");
      }
      case 7 -> modrm == 0xE0 ? "fnstsw ax" : "fpu";
      default -> "fpu";
    };
  }

  private static String formatFpuD9(int modrm, int rm) {
    if (modrm >= 0xC0 && modrm <= 0xC7) {
      return "fld st" + rm;
    }
    if (modrm >= 0xC8 && modrm <= 0xCF) {
      return "fxch st" + rm;
    }
    return switch (modrm) {
      case 0xE0 -> "fchs";
      case 0xE1 -> "fabs";
      case 0xE4 -> "ftst";
      case 0xE5 -> "fxam";
      case 0xE8 -> "fld1";
      case 0xE9 -> "fldl2t";
      case 0xEA -> "fldl2e";
      case 0xEB -> "fldpi";
      case 0xEC -> "fldlg2";
      case 0xED -> "fldln2";
      case 0xEE -> "fldz";
      case 0xF0 -> "f2xm1";
      case 0xF1 -> "fyl2x";
      case 0xF2 -> "fptan";
      case 0xF3 -> "fpatan";
      case 0xF4 -> "fxtract";
      case 0xF5 -> "fprem1";
      case 0xF6 -> "fdecstp";
      case 0xF7 -> "fincstp";
      case 0xF8 -> "fprem";
      case 0xF9 -> "fyl2xp1";
      case 0xFA -> "fsqrt";
      case 0xFB -> "fsincos";
      case 0xFC -> "frndint";
      case 0xFD -> "fscale";
      case 0xFE -> "fsin";
      case 0xFF -> "fcos";
      default -> "fpu";
    };
  }

  private static boolean isWordMemoryOperand(int modrm, String remainder) {
    return ((modrm >>> 6) & 3) != 3 && !remainder.contains("%Eb");
  }

  private static int modRmDisplacementLength(int modrm) {
    int mod = (modrm >>> 6) & 3;
    int rm = modrm & 7;
    if (mod == 0 && rm == 6) {
      return 2;
    }
    return switch (mod) {
      case 1 -> 1;
      case 2 -> 2;
      default -> 0;
    };
  }

  private static String replaceGeneralRegisterNames(String template, boolean bit32) {
    if (bit32) {
      return template.replace("%eax", "eax").replace("%ecx", "ecx")
          .replace("%edx", "edx").replace("%ebx", "ebx")
          .replace("%esp", "esp").replace("%ebp", "ebp")
          .replace("%esi", "esi").replace("%edi", "edi");
    }

    return template
        .replace("%eax", "ax").replace("%ecx", "cx")
        .replace("%edx", "dx").replace("%ebx", "bx")
        .replace("%esp", "sp").replace("%ebp", "bp")
        .replace("%esi", "si").replace("%edi", "di")
        .replace("eax", "ax").replace("ecx", "cx")
        .replace("edx", "dx").replace("ebx", "bx")
        .replace("esp", "sp").replace("ebp", "bp")
        .replace("esi", "si").replace("edi", "di");
  }

  private static String replaceBranches(String template, int[] bytes, int operandIndex,
      int offset, int flags) {
    String result = template;
    if (!result.contains("%J")) {
      return result;
    }

    int length = template.contains("%Jb") ? 1 : 2;
    int valueIndex = operandIndex;
    if (valueIndex >= bytes.length || bytes[valueIndex] < 0) {
      return result.replace("%Jb", "????").replace("%Jv", "????");
    }

    if (length == 1) {
      int displacement = (byte) bytes[valueIndex];
      int target = (offset + 2 + displacement) & 0xFFFF;
      String branch = String.format(Locale.ROOT, "%04X", target);
      if (template.startsWith("jne ") || template.startsWith("je ")
          || template.startsWith("jb ") || template.startsWith("jnbe ")) {
        boolean jumped = template.startsWith("jne ")
            ? (flags & 0x40) == 0
            : template.startsWith("je ") ? (flags & 0x40) != 0 : true;
        branch += jumped ? " (jmp)" : " (no jmp)";
      }
      result = result.replace("%Jb", branch);
    } else {
      int low = bytes[valueIndex] & 0xFF;
      int high = valueIndex + 1 < bytes.length ? bytes[valueIndex + 1] & 0xFF : 0;
      int displacement = (short) (low | high << 8);
      int target = (offset + 3 + displacement) & 0xFFFF;
      result = result.replace("%Jv", String.format(Locale.ROOT, "%04X", target));
    }
    return result;
  }

  private static String replaceModRmPlaceholders(String template, int[] bytes,
      int operandIndex) {
    if (operandIndex >= bytes.length || bytes[operandIndex] < 0
        || template.indexOf('%') < 0) {
      return template;
    }

    int modrm = bytes[operandIndex];
    int mod = (modrm >>> 6) & 3;
    int reg = (modrm >>> 3) & 7;
    int rm = modrm & 7;
    String general8 = GENERAL_8[reg];
    String general16 = GENERAL_16[reg];
    String memory = mod == 3
        ? GENERAL_16[rm]
        : formatMemory(bytes, operandIndex + 1, mod, rm);

    String result = template;
    result = result.replace("%Eb", mod == 3 ? GENERAL_8[rm] : memory)
        .replace("%Gb", general8)
        .replace("%Ev", mod == 3 ? GENERAL_16[rm] : memory)
        .replace("%Gv", general16)
        .replace("%Ew", mod == 3 ? GENERAL_16[rm] : memory)
        .replace("%Sw", SEGMENT[reg])
        .replace("%Rw", GENERAL_16[rm])
        .replace("%Cd", "cr" + reg)
        .replace("%Dd", "dr" + reg)
        .replace("%Td", "tr" + reg)
        .replace("%Rd", GENERAL_16[reg])
        .replace("%M ", memory)
        .replace("%Ma", memory)
        .replace("%Mp", memory)
        .replace("%Ms", memory);
    return result;
  }

  private static String formatModRm(int[] bytes, int modrmIndex, boolean byteSize) {
    if (modrmIndex >= bytes.length || bytes[modrmIndex] < 0) {
      return "mem";
    }
    int modrm = bytes[modrmIndex];
    int mod = (modrm >>> 6) & 3;
    int rm = modrm & 7;
    if (mod == 3) {
      return byteSize ? GENERAL_8[rm] : GENERAL_16[rm];
    }
    return formatMemory(bytes, modrmIndex + 1, mod, rm);
  }

  private static String formatMemory(int[] bytes, int displacementIndex, int mod, int rm) {
    String memory = "[" + MEMORY_16[rm] + "]";
    if (mod == 0 && rm == 6) {
      memory = "[" + readWord(bytes, displacementIndex) + "]";
    } else if (mod == 1 && displacementIndex < bytes.length) {
      memory = "[" + MEMORY_16[rm] + signedByte(bytes[displacementIndex]) + "]";
    } else if (mod == 2) {
      memory = "[" + MEMORY_16[rm] + signedWord(bytes, displacementIndex) + "]";
    }
    return memory;
  }

  private static String signedByte(int value) {
    int signed = (byte) value;
    return signed >= 0 ? "+" + String.format(Locale.ROOT, "%02X", signed)
        : "-" + String.format(Locale.ROOT, "%02X", -signed);
  }

  private static String signedWord(int[] bytes, int index) {
    int value = readWordValue(bytes, index);
    int signed = (short) value;
    return signed >= 0 ? "+" + String.format(Locale.ROOT, "%04X", signed)
        : "-" + String.format(Locale.ROOT, "%04X", -signed);
  }

  private static String readWord(int[] bytes, int index) {
    return String.format(Locale.ROOT, "%04X", readWordValue(bytes, index));
  }

  private static int readWordValue(int[] bytes, int index) {
    int low = index < bytes.length ? bytes[index] & 0xFF : 0;
    int high = index + 1 < bytes.length ? bytes[index + 1] & 0xFF : 0;
    return low | high << 8;
  }

  private static String replaceImmediates(String template, int[] bytes, int operandIndex) {
    String result = template;
    if (result.contains("%Ib")) {
      int value = operandIndex < bytes.length ? bytes[operandIndex] & 0xFF : 0;
      result = result.replace("%Ib", String.format(Locale.ROOT, "%02X", value));
    }
    if (result.contains("%Iw")) {
      int valueIndex = operandIndex;
      result = result.replace("%Iw", readWord(bytes, valueIndex));
    }
    if (result.contains("%Iv") || result.contains("%Ix")) {
      int valueIndex = operandIndex;
      String value = readWord(bytes, valueIndex);
      result = result.replace("%Iv", value).replace("%Ix", value);
    }
    if (result.contains("%Oc") || result.contains("%Ov")) {
      int low = operandIndex < bytes.length ? bytes[operandIndex] & 0xFF : 0;
      int high = operandIndex + 1 < bytes.length ? bytes[operandIndex + 1] & 0xFF : 0;
      result = result.replace("%Oc", String.format(Locale.ROOT, "%04X", low | high << 8))
          .replace("%Ov", String.format(Locale.ROOT, "%04X", low | high << 8));
    }
    if (result.contains("%Ap")) {
      result = result.replace("%Ap", readWord(bytes, operandIndex + 2)
          + ":" + readWord(bytes, operandIndex));
    }
    return result;
  }
}
