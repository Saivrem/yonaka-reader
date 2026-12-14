package org.dustyroom.be.utils;

import org.dustyroom.support.files.MissingPath;
import org.dustyroom.support.files.PathFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.File;
import java.io.IOException;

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
        File folder = notesFolder();
        assertTrue(FileUtils.isNotEmptyDirectory.test(folder));
        assertFalse(FileUtils.containsImages.test(folder));
    }

    @Test
    void usesExistingSavedDirectory() throws IOException {
        File saved = savedFolder();
        assertEquals(saved, FileUtils.resolve(saved.toString(), directory.toString()));
    }

    @Test
    void ignoresARegularFile() throws IOException {
        assertFallsBack(archive().toString());
    }

    @Test
    void ignoresDeletedDirectories() throws IOException {
        assertFallsBack(deletedFolder().toString());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("missingPaths")
    void fallsBackForRelativeAndMalformedPaths(MissingPath example) {
        assertFallsBack(example.getPath());
    }
}
