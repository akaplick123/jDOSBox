package jdos.dos;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import jdos.util.IntRef;
import jdos.util.StringRef;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DOSDriveCacheTest {

  @TempDir
  Path tempDir;

  @Test
  void findFirstSeesFileAddedWithDosSeparatorsToCachedDirectory() throws IOException {
    Path nestedDir = Files.createDirectory(tempDir.resolve("HO"));
    DOS_Drive_Cache cache = new DOS_Drive_Cache(tempDir + File.separator);
    String fileName = "~TMP0000.TMP";
    String dosPath = tempDir + File.separator + "HO\\" + fileName;

    cache.GetExpandName(nestedDir + File.separator + "cached-entry.tmp");
    Files.createFile(nestedDir.resolve(fileName));
    cache.AddEntry(dosPath, true);

    assertThat(findNames(cache, nestedDir + File.separator)).contains(fileName);

    Files.delete(nestedDir.resolve(fileName));
    cache.DeleteEntry(dosPath);

    assertThat(findNames(cache, nestedDir + File.separator)).doesNotContain(fileName);
  }

  private Set<String> findNames(DOS_Drive_Cache cache, String path) {
    IntRef searchId = new IntRef(0);
    assertThat(cache.FindFirst(path, searchId)).isTrue();

    Set<String> names = new HashSet<>();
    StringRef name = new StringRef();
    while (cache.FindNext(searchId.value, name)) {
      names.add(name.value);
    }
    return names;
  }
}
