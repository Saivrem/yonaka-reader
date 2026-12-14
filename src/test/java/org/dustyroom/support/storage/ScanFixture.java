package org.dustyroom.support.storage;

import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryScan;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.support.LanguageFixture;
import org.dustyroom.support.books.ImageTestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;

public abstract class ScanFixture extends LanguageFixture {
    @TempDir
    private Path directory;
    private Path root;
    private int checks;

    @BeforeEach
    protected final void createLibraryTree() throws IOException {
        ScanTree tree = json("/storage/library/scan-input.json", ScanTree.class);
        root = Files.createDirectory(directory.resolve(tree.getRoot()));
        byte[] invalidPage = tree.getPage().getBytes(StandardCharsets.UTF_8);
        for (Map.Entry<String, String> archive : tree.getArchives().entrySet()) {
            Path target = root.resolve(archive.getKey());
            Files.createDirectories(target.getParent());
            ImageTestFixtures.writeZip(target, Map.of(archive.getValue(), invalidPage));
        }
        for (Map.Entry<String, String> file : tree.getFiles().entrySet()) {
            Files.writeString(root.resolve(file.getKey()), file.getValue());
        }
    }

    protected final LibraryScan scan() throws IOException {
        return new LibraryScanner().scan(root, () -> false);
    }

    protected final void assertLibrary(LibraryScan found) {
        LibraryImport[] expected = json("/storage/library/scan-expected.json", LibraryImport[].class);
        for (LibraryImport work : expected) {
            work.setRoot(root.resolve(work.getRoot()).toString());
            for (LibrarySource source : work.getSources()) {
                source.setPath(root.resolve(source.getPath()).toString());
            }
        }
        assertEquals(List.of(expected), found.works());

        // Warning order follows the file system's directory stream.
        String[] warnings = json("/storage/library/scan-warnings.json", String[].class);
        assertEquals(List.of(warnings), found.warnings()
                                             .stream()
                                             .sorted()
                                             .toList());
    }

    protected final void scanUntilCancelled(int checksBeforeCancellation) throws IOException {
        new LibraryScanner().scan(root, () -> ++checks > checksBeforeCancellation);
    }
}
