package jdos.debug;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import jdos.cpu.Paging;
import jdos.hardware.Memory;
import jdos.misc.setup.Property;
import jdos.misc.setup.Section_prop;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

@ResourceLock("jdosbox-static-state")
class MemoryDumpTest {

  @BeforeEach
  void setUp() {
    Section_prop section = new Section_prop("dosbox");
    section.Add_int("memsize", Property.Changeable.OnlyAtStart, 4);
    Paging.PAGING_Init.call(section);
    Memory.MEM_Init.call(section);
  }

  @AfterEach
  void tearDown() {
    Memory.MEM_ShutDown.call(null);
    Paging.PAGING_ShutDown.call(null);
  }

  @Test
  void textDumpWritesSegmentOffsetAndSixteenByteRows() throws Exception {
    for (int i = 0; i < 17; i++) {
      Memory.phys_writeb(0x100 + i, i);
    }
    ByteArrayOutputStream output = new ByteArrayOutputStream();

    MemDump.writeTextMemoryDump(output, 0x1234, 0x20, 0x100, 17);

    assertThat(output.toString()).isEqualTo(
        "1234:0020   00 01 02 03 04 05 06 07 08 09 0A 0B 0C 0D 0E 0F \n"
            + "1234:0030   10 \n");
  }

  @Test
  void binaryDumpWritesRawMemoryBytes() throws Exception {
    Memory.phys_writeb(0x200, 0xA1);
    Memory.phys_writeb(0x201, 0xB2);
    Memory.phys_writeb(0x202, 0xC3);
    ByteArrayOutputStream output = new ByteArrayOutputStream();

    MemDump.writeBinaryMemoryDump(output, 0x200, 3);

    assertThat(output.toByteArray()).containsExactly((byte) 0xA1, (byte) 0xB2, (byte) 0xC3);
  }
}
