package org.dustyroom.support.files;

import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.utils.FileUtils;
import org.dustyroom.support.TestResources;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class PathFixture {
    private final Locations locations = TestResources.json("/files/locations.json", Locations.class);

    @TempDir
    protected Path directory;

    protected static MissingPath[] missingPaths() {
        return TestResources.json("/files/missing.json", MissingPath[].class);
    }

    protected File entry(String name, boolean folder) throws IOException {
        Path path = directory.resolve(name);
        if (folder) {
            return Files.createDirectory(path).toFile();
        }
        return Files.createFile(path).toFile();
    }

    protected void expectChapterOrder(String first, boolean firstFolder, String second, boolean secondFolder) {
        LibrarySource before = new LibrarySource(first, first, firstFolder);
        LibrarySource after = new LibrarySource(second, second, secondFolder);

        Comparator<LibrarySource> order = FileUtils.chapterOrder(LibrarySource::getTitle, source -> !source.isDirectory());

        assertTrue(order.compare(before, after) < 0, first + " before " + second);
        assertTrue(order.compare(after, before) > 0, second + " after " + first);
    }

    protected File notesFolder() throws IOException {
        entry(locations.getNotes(), false);
        return directory.toFile();
    }

    protected File savedFolder() throws IOException {
        return entry(locations.getSaved(), true);
    }

    protected File archive() throws IOException {
        return entry(locations.getArchive(), false);
    }

    protected File deletedFolder() throws IOException {
        File folder = entry(locations.getDeleted(), true);
        Files.delete(folder.toPath());
        return folder;
    }

    protected void assertFallsBack(String path) {
        assertEquals(directory.toFile(), FileUtils.resolve(path, directory.toString()));
    }

    protected void createFiles() throws IOException {
        for (String name : TestResources.text("/files/names.txt").lines().toList()) {
            Files.createFile(directory.resolve(name));
        }
    }

    protected List<String> expectedNames() {
        return TestResources.text("/files/sorted.txt").lines().toList();
    }

    protected List<String> names(List<File> files) {
        return files
                .stream()
                .map(File::getName)
                .toList();
    }
}
