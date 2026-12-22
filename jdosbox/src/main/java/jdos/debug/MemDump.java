package jdos.debug;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import jdos.hardware.Memory;
import jdos.hardware.RAM;

final class MemDump {

  static final String TEXT_FILE = "MEMDUMP.TXT";
  static final String BINARY_FILE = "MEMDUMP.BIN";

  private MemDump() {}

  static void export(int segment, int offset, int startAddress, long length) throws IOException {
    try (FileOutputStream textOutput = new FileOutputStream(TEXT_FILE);
        FileOutputStream binaryOutput = new FileOutputStream(BINARY_FILE)) {
      writeTextMemoryDump(textOutput, segment, offset, startAddress, length);
      writeBinaryMemoryDump(binaryOutput, startAddress, length);
    }
  }

  static void writeTextMemoryDump(
      OutputStream output, int segment, int offset, int startAddress, long length)
      throws IOException {
    for (long position = 0; position < length;) {
      int lineLength = (int) Math.min(16, length - position);
      StringBuilder line = new StringBuilder(
          String.format(Locale.ROOT, "%04X:%04X   ", segment, offset + (int) position));
      for (int i = 0; i < lineLength; i++) {
        line.append(readByte(startAddress + (int) position + i)).append(' ');
      }
      line.append('\n');
      output.write(line.toString().getBytes(StandardCharsets.UTF_8));
      position += lineLength;
    }
  }

  static void writeBinaryMemoryDump(OutputStream output, int startAddress, long length)
      throws IOException {
    for (long i = 0; i < length; i++) {
      String value = readByte(startAddress + (int) i);
      output.write("??".equals(value) ? 0 : Integer.parseInt(value, 16));
    }
  }

  private static String readByte(int address) {
    if (RAM.direct == null) {
      return "??";
    }
    try {
      return String.format(Locale.ROOT, "%02X", Memory.mem_readb(address) & 0xFF);
    } catch (IndexOutOfBoundsException e) {
      return "??";
    }
  }
}
