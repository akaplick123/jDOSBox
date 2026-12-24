package jdos.debug;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import jdos.cpu.CPU_Regs;
import jdos.hardware.Memory;

class CpuLog {
  public enum LogType {
    SHORT,
    NORMAL,
    LONG,
    COVERAGE,
    CUSTOM
  }

  public static final String FILE_NAME = "CPULOG.TXT";

  @FunctionalInterface
  interface OutputStreamProvider {
    OutputStream open() throws IOException;
  }

  private static final CpuLog INSTANCE =
      new CpuLog(() -> new FileOutputStream(FILE_NAME), Clock.systemDefaultZone());

  private volatile LogType logType = LogType.NORMAL;
  private volatile int remaining;
  private volatile boolean unlimited;
  private volatile OutputStream output;
  private volatile String lastError;
  private volatile Runnable onStart;
  private volatile Runnable onStop;
  private volatile Runnable onComplete;
  private volatile Instant startTime;
  private volatile Instant endTime;
  private volatile Instant firstLineTime;
  private final OutputStreamProvider outputStreamProvider;
  private final Clock clock;

  private static final DateTimeFormatter TIME_FORMAT =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

  CpuLog(OutputStreamProvider outputStreamProvider, Clock clock) {
    this.outputStreamProvider = outputStreamProvider;
    this.clock = clock;
  }

  public static CpuLog getInstance() {
    return INSTANCE;
  }

  public void setLifecycleListener(Runnable onStart, Runnable onStop) {
    this.onStart = onStart;
    this.onStop = onStop;
  }

  public void setCompletionListener(Runnable onComplete) {
    this.onComplete = onComplete;
  }

  public synchronized void start(LogType type, int instructionCount) {
    stop(false);
    if (instructionCount < 0) {
      throw new IllegalArgumentException("Instruction count cannot be negative");
    }

    lastError = null;
    try {
      output = outputStreamProvider.open();
      logType = type;
      unlimited = instructionCount == 0;
      remaining = instructionCount;
      startTime = clock.instant();
      endTime = null;
      firstLineTime = null;
      if (onStart != null) {
        onStart.run();
      }
    } catch (IOException e) {
      output = null;
      lastError = e.getMessage();
    }
  }

  public synchronized void stop() {
    stop(true, false);
  }

  public synchronized void complete() {
    stop(true, true);
  }

  private synchronized void stop(boolean notify) {
    stop(notify, false);
  }

  private synchronized void stop(boolean notify, boolean completed) {
    if (output == null) {
      return;
    }
    try {
      output.close();
    } catch (IOException e) {
      lastError = e.getMessage();
    } finally {
      output = null;
      remaining = 0;
      unlimited = false;
      endTime = clock.instant();
      if (notify && onStop != null) {
        onStop.run();
      }
      if (completed && onComplete != null) {
        onComplete.run();
      }
    }
  }

  public synchronized boolean isActive() {
    return output != null;
  }

  public LogType getLogType() {
    return logType;
  }

  public String getLastError() {
    return lastError;
  }

  public synchronized String formatStartMessage() {
    String timestamp = formatTimestamp(startTime);
    return String.format(Locale.ROOT,
        "DEBUG: [%s] Starting %s CPU log in %s",
        timestamp, logType.name(), FILE_NAME);
  }

  public synchronized String formatStopMessage() {
    String timestamp = formatTimestamp(endTime);
    return String.format(Locale.ROOT,
        "DEBUG: [%s] CPU log %s closed after %s",
        timestamp, FILE_NAME, formatDuration());
  }

  private String formatTimestamp(Instant time) {
    if (time == null) {
      return "unknown";
    }
    return TIME_FORMAT.format(time.atZone(ZoneId.systemDefault()));
  }

  private String formatDuration() {
    if (firstLineTime == null || endTime == null) {
      return "0 ms";
    }
    Duration elapsed = Duration.between(firstLineTime, endTime);
    if (elapsed.isNegative()) {
      elapsed = Duration.ZERO;
    }
    long elapsedMillis = elapsed.toMillis();

    long hours = elapsedMillis / 3_600_000;
    elapsedMillis %= 3_600_000;
    long minutes = elapsedMillis / 60_000;
    elapsedMillis %= 60_000;
    long seconds = elapsedMillis / 1_000;
    long millis = elapsedMillis % 1_000;

    if (hours > 0) {
      return String.format(Locale.ROOT, "%dh %dm %d.%03ds",
          hours, minutes, seconds, millis);
    }
    if (minutes > 0) {
      return String.format(Locale.ROOT, "%dm %d.%03ds",
          minutes, seconds, millis);
    }
    if (seconds > 0) {
      return String.format(Locale.ROOT, "%d.%03ds", seconds, millis);
    }
    return String.format(Locale.ROOT, "%d ms", millis);
  }

  public synchronized void logCurrentInstruction() {
    if (output == null) {
      return;
    }

    String line = formatCurrentInstruction();
    try {
      output.write(line.getBytes(StandardCharsets.UTF_8));
      output.flush();
      if (firstLineTime == null) {
        firstLineTime = clock.instant();
      }
    } catch (IOException e) {
      lastError = e.getMessage();
      stop();
      return;
    }

    if (!unlimited) {
      remaining--;
      if (remaining == 0) {
        complete();
      }
    }
  }

  private String formatLongInstruction(int segment, int offset, int address) {
    int[] bytes = new int[16];
    for (int i = 0; i < bytes.length; i++) {
      try {
        bytes[i] = Memory.mem_readb(address + i) & 0xFF;
      } catch (RuntimeException e) {
        bytes[i] = -1;
      }
    }

    String disassembly = CpuDisassembler.disassemble(offset, bytes, CPU_Regs.flags);
    String memoryValue = formatMemoryValue(bytes, disassembly).trim();
    String instructionDescription;
    if (disassembly.length() + memoryValue.length() < 56) {
      instructionDescription = disassembly + " ".repeat(55 - memoryValue.length() - disassembly.length()) + memoryValue;
    } else if (disassembly.length() < 56) {
      instructionDescription = disassembly;
    } else {
      instructionDescription = disassembly.substring(0, 56);
    }
    String disassemblyField = String.format(Locale.ROOT, "%-56s", instructionDescription);

    StringBuilder result = new StringBuilder();
    result.append(String.format(Locale.ROOT, "%04X:%08X ", segment, offset));
    result.append(disassemblyField);
    result.append(String.format(Locale.ROOT,
        "EAX:%08X EBX:%08X ECX:%08X EDX:%08X",
        CPU_Regs.reg_eax.dword,
        CPU_Regs.reg_ebx.dword,
        CPU_Regs.reg_ecx.dword,
        CPU_Regs.reg_edx.dword));
    result.append(String.format(Locale.ROOT,
        " ESI:%08X EDI:%08X EBP:%08X ESP:%08X",
        CPU_Regs.reg_esi.dword,
        CPU_Regs.reg_edi.dword,
        CPU_Regs.reg_ebp.dword,
        CPU_Regs.reg_esp.dword));
    result.append(String.format(Locale.ROOT,
        " DS:%04X ES:%04X FS:%04X GS:%04X SS:%04X",
        CPU_Regs.reg_dsVal.dword & 0xFFFF,
        CPU_Regs.reg_esVal.dword & 0xFFFF,
        CPU_Regs.reg_fsVal.dword & 0xFFFF,
        CPU_Regs.reg_gsVal.dword & 0xFFFF,
        CPU_Regs.reg_ssVal.dword & 0xFFFF));
    result.append(String.format(Locale.ROOT,
        " CF:%d ZF:%d SF:%d OF:%d AF:%d PF:%d IF:%d",
        (CPU_Regs.flags & CPU_Regs.CF) != 0 ? 1 : 0,
        (CPU_Regs.flags & CPU_Regs.ZF) != 0 ? 1 : 0,
        (CPU_Regs.flags & CPU_Regs.SF) != 0 ? 1 : 0,
        (CPU_Regs.flags & CPU_Regs.OF) != 0 ? 1 : 0,
        (CPU_Regs.flags & CPU_Regs.AF) != 0 ? 1 : 0,
        (CPU_Regs.flags & CPU_Regs.PF) != 0 ? 1 : 0,
        (CPU_Regs.flags & CPU_Regs.IF) != 0 ? 1 : 0));
    return result.toString() + System.lineSeparator();
  }

  private String formatCustomInstruction(int segment, int offset, int address) {
    int[] bytes = new int[16];
    for (int i = 0; i < bytes.length; i++) {
      try {
        bytes[i] = Memory.mem_readb(address + i) & 0xFF;
      } catch (RuntimeException e) {
        bytes[i] = -1;
      }
    }

    int length = Math.clamp(CpuDisassembler.getInstructionLength(bytes), 1, bytes.length);
    StringBuilder instructionBytes = new StringBuilder();
    for (int i = 0; i < length; i++) {
      if (i > 0) {
        instructionBytes.append(' ');
      }
      if (bytes[i] < 0) {
        instructionBytes.append("??");
      } else {
        instructionBytes.append(String.format(Locale.ROOT, "%02X", bytes[i]));
      }
    }
    instructionBytes.repeat(" ", Math.max(0, 5 - length) * 3);

    String disassembly = CpuDisassembler.disassemble(offset, bytes, CPU_Regs.flags)
        .replaceAll("\\s+", " ").trim();
    String memoryValue = formatMemoryValue(bytes, disassembly).trim();
    return String.format(Locale.ROOT, "%04X:%08X | %s | %s | %s%n",
        segment, offset, instructionBytes, memoryValue, disassembly);
  }

  private String formatMemoryValue(int[] bytes, String disassembly) {
    if (!disassembly.contains("[") || bytes == null) {
      return "";
    }

    int index = 0;
    int segmentOverride = -1;
    while (index < bytes.length && isInstructionPrefix(bytes[index])) {
      switch (bytes[index]) {
        case 0x26 -> segmentOverride = CPU_Regs.es;
        case 0x2E -> segmentOverride = CPU_Regs.cs;
        case 0x36 -> segmentOverride = CPU_Regs.ss;
        case 0x3E -> segmentOverride = CPU_Regs.ds;
        case 0x64 -> segmentOverride = CPU_Regs.fs;
        case 0x65 -> segmentOverride = CPU_Regs.gs;
        case 0x67 -> {
          return "";
        }
        default -> { }
      }
      index++;
    }

    if (index >= bytes.length || bytes[index] < 0) {
      return "";
    }
    int opcode = bytes[index];
    int modRmIndex = opcode == 0x0F ? index + 2 : index + 1;
    if (modRmIndex >= bytes.length || bytes[modRmIndex] < 0) {
      return "";
    }

    int modRm = bytes[modRmIndex];
    int mod = (modRm >>> 6) & 3;
    int rm = modRm & 7;
    if (mod == 3) {
      return "";
    }

    int displacementIndex = modRmIndex + 1;
    int effectiveOffset;
    if (mod == 0 && rm == 6) {
      effectiveOffset = readWord(bytes, displacementIndex);
    } else {
      effectiveOffset = switch (rm) {
        case 0 -> CPU_Regs.reg_ebx.word() + CPU_Regs.reg_esi.word();
        case 1 -> CPU_Regs.reg_ebx.word() + CPU_Regs.reg_edi.word();
        case 2 -> CPU_Regs.reg_ebp.word() + CPU_Regs.reg_esi.word();
        case 3 -> CPU_Regs.reg_ebp.word() + CPU_Regs.reg_edi.word();
        case 4 -> CPU_Regs.reg_esi.word();
        case 5 -> CPU_Regs.reg_edi.word();
        case 6 -> CPU_Regs.reg_ebp.word();
        default -> CPU_Regs.reg_ebx.word();
      };
      if (mod == 1) {
        effectiveOffset += (byte) bytes[displacementIndex];
      } else if (mod == 2) {
        effectiveOffset += readWord(bytes, displacementIndex);
      }
    }
    effectiveOffset &= 0xFFFF;

    if (segmentOverride < 0) {
      segmentOverride = mod != 0 && (rm == 2 || rm == 3 || rm == 6)
          ? CPU_Regs.ss : CPU_Regs.ds;
    }
    int segmentBase = switch (segmentOverride) {
      case CPU_Regs.es -> CPU_Regs.reg_esPhys.dword;
      case CPU_Regs.cs -> CPU_Regs.reg_csPhys.dword;
      case CPU_Regs.ss -> CPU_Regs.reg_ssPhys.dword;
      case CPU_Regs.ds -> CPU_Regs.reg_dsPhys.dword;
      case CPU_Regs.fs -> CPU_Regs.reg_fsPhys.dword;
      case CPU_Regs.gs -> CPU_Regs.reg_gsPhys.dword;
      default -> throw new IllegalStateException("Unknown segment override");
    };
    String segmentName = switch (segmentOverride) {
      case CPU_Regs.es -> "es";
      case CPU_Regs.cs -> "cs";
      case CPU_Regs.ss -> "ss";
      case CPU_Regs.ds -> "ds";
      case CPU_Regs.fs -> "fs";
      case CPU_Regs.gs -> "gs";
      default -> throw new IllegalStateException("Unknown segment override");
    };

    String value;
    try {
      value = String.format(Locale.ROOT, "%04X",
          Memory.mem_readw(segmentBase + effectiveOffset) & 0xFFFF);
    } catch (RuntimeException e) {
      value = "????";
    }
    return String.format(Locale.ROOT, " %s:[%04X]=%s",
        segmentName, effectiveOffset, value);
  }

  private static boolean isInstructionPrefix(int opcode) {
    return opcode == 0x26 || opcode == 0x2E || opcode == 0x36 || opcode == 0x3E
        || opcode == 0x64 || opcode == 0x65 || opcode == 0x66 || opcode == 0x67
        || opcode == 0xF0 || opcode == 0xF2 || opcode == 0xF3;
  }

  private static int readWord(int[] bytes, int index) {
    int low = index < bytes.length ? bytes[index] & 0xFF : 0;
    int high = index + 1 < bytes.length ? bytes[index + 1] & 0xFF : 0;
    return low | high << 8;
  }

  private String formatCurrentInstruction() {
    int segment = CPU_Regs.reg_csVal.dword & 0xFFFF;
    int offset = CPU_Regs.reg_eip;
    int address = CPU_Regs.reg_csPhys.dword + offset;

    if (logType == LogType.COVERAGE) {
      return String.format(Locale.ROOT, "%04X:%08X%n", segment, offset);
    }

    if (logType == LogType.CUSTOM) {
      return formatCustomInstruction(segment, offset, address);
    }

    if (logType == LogType.LONG) {
      return formatLongInstruction(segment, offset, address);
    }

    StringBuilder result = new StringBuilder();
    result.append(String.format(Locale.ROOT, "%04X:%08X", segment, offset));

    result.append(String.format(Locale.ROOT,
        "  EAX:%08X EBX:%08X ECX:%08X EDX:%08X",
        CPU_Regs.reg_eax.dword, CPU_Regs.reg_ebx.dword,
        CPU_Regs.reg_ecx.dword, CPU_Regs.reg_edx.dword));
    result.append(String.format(Locale.ROOT,
        " ESI:%08X EDI:%08X EBP:%08X ESP:%08X",
        CPU_Regs.reg_esi.dword, CPU_Regs.reg_edi.dword,
        CPU_Regs.reg_ebp.dword, CPU_Regs.reg_esp.dword));

    if (logType != LogType.SHORT) {
      result.append(String.format(Locale.ROOT,
          " DS:%04X ES:%04X FS:%04X GS:%04X SS:%04X",
          CPU_Regs.reg_dsVal.dword & 0xFFFF,
          CPU_Regs.reg_esVal.dword & 0xFFFF,
          CPU_Regs.reg_fsVal.dword & 0xFFFF,
          CPU_Regs.reg_gsVal.dword & 0xFFFF,
          CPU_Regs.reg_ssVal.dword & 0xFFFF));
    }

    result.append(String.format(Locale.ROOT,
        " CF:%d ZF:%d SF:%d OF:%d AF:%d PF:%d IF:%d",
        (CPU_Regs.flags & CPU_Regs.CF) != 0 ? 1 : 0,
        (CPU_Regs.flags & CPU_Regs.ZF) != 0 ? 1 : 0,
        (CPU_Regs.flags & CPU_Regs.SF) != 0 ? 1 : 0,
        (CPU_Regs.flags & CPU_Regs.OF) != 0 ? 1 : 0,
        (CPU_Regs.flags & CPU_Regs.AF) != 0 ? 1 : 0,
        (CPU_Regs.flags & CPU_Regs.PF) != 0 ? 1 : 0,
        (CPU_Regs.flags & CPU_Regs.IF) != 0 ? 1 : 0));

    if (logType == LogType.LONG) {
      result.append(String.format(Locale.ROOT,
          " TF:%d VM:%d FLG:%08X",
          (CPU_Regs.flags & CPU_Regs.TF) != 0 ? 1 : 0,
          (CPU_Regs.flags & CPU_Regs.VM) != 0 ? 1 : 0,
          CPU_Regs.flags));
    }

    return result + System.lineSeparator();
  }
}
