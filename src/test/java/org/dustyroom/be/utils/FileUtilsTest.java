package org.dustyroom.be.utils;

import org.dustyroom.support.files.PathFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileUtilsTest extends PathFixture {
    @ParameterizedTest(name = "[{index}] {0}")
    @CsvFileSource(resources = "/files/extensions.csv")
    void classifiesOnlyEligibleFinalExtensions(String path, boolean image, boolean archive) {
        assertEquals(image, FileUtils.isSupportedImage(path));
        assertEquals(archive, FileUtils.isSupportedArchive(path));
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/files/entries.csv")
    void filePredicatesRequireTheExpectedRealFileType(String name, boolean folder, boolean image,
                                                       boolean archive) throws IOException {
        File file = entry(name, folder);
        assertEquals(image, FileUtils.isImage.test(file));
        assertEquals(archive, FileUtils.isZipFile.test(file));
    }

    @Test
    void returnsOnlyNaturallySortedMatchingFiles() throws IOException {
        createFiles();
        assertEquals(expectedNames(), names(FileUtils.getSortedFiles(directory.toFile(), FileUtils.isImage)));
    }

    @Test
    void missingParentHasNoSiblings() {
        assertTrue(FileUtils.getSortedFilesFromParent(null, FileUtils.isImage).isEmpty());
    }

    @Test
    void distinguishesNonEmptyDirectoriesFromDirectoriesContainingImages() throws IOException {
        entry("notes.txt", false);
        assertTrue(FileUtils.isNotEmptyDirectory.test(directory.toFile()));
        assertFalse(FileUtils.containsImages.test(directory.toFile()));
    }

    @Test
    void usesExistingSavedDirectory() throws IOException {
        Path saved = Files.createDirectory(directory.resolve("日本語 books"));
        assertEquals(saved.toFile(), FileUtils.resolve(saved.toString(), directory.toString()));
    }

    @Test
    void ignoresARegularFile() throws IOException {
        assertFallsBack(entry("book.zip", false).toString());
    }

    @Test
    void ignoresDeletedDirectories() throws IOException {
        Path deleted = Files.createDirectory(directory.resolve("deleted"));
        Files.delete(deleted);
        assertFallsBack(deleted.toString());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("missingPaths")
    void fallsBackForRelativeAndMalformedPaths(String name, String path) {
        assertFallsBack(path);
    }

    private void assertFallsBack(String path) {
        assertEquals(directory.toFile(), FileUtils.resolve(path, directory.toString()));
    }
}
