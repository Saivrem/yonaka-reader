package org.dustyroom.support.storage;

import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryScan;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.support.LanguageFixture;
import org.dustyroom.support.books.ImageTestFixtures;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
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

    protected final void createLibraryTree() throws IOException {
        root = Files.createDirectory(directory.resolve("source"));
        ScanTree tree = json("/storage/library/scan-input.json", ScanTree.class);
        for (Map.Entry<String, String> archive : tree.getArchives().entrySet()) {
            Path target = root.resolve(archive.getKey());
            Files.createDirectories(target.getParent());
            ImageTestFixtures.writeZip(target, Map.of(archive.getValue(), new byte[]{1}));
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

    protected final void cancelBeforeScan() throws IOException {
        new LibraryScanner().scan(root, () -> true);
    }

    protected final void cancelDuringScan() throws IOException {
        new LibraryScanner().scan(root, () -> ++checks > 3);
    }
}
