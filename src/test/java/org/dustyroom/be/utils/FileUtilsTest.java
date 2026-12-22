package org.dustyroom.be.utils;

import org.dustyroom.be.models.book.BookFormat;
import org.dustyroom.support.files.MissingPath;
import org.dustyroom.support.files.PathFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.File;
import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileUtilsTest extends PathFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/files/chapter-order.csv")
    void comparesChapterNames(String example, String first, boolean firstFolder, String second, boolean secondFolder)
            throws IOException {
        expectChapterOrder(first, firstFolder, second, secondFolder);
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvFileSource(resources = "/files/extensions.csv")
    void classifiesOnlyEligibleFinalExtensions(String name, BookFormat expected) {
        assertEquals(expected, FileUtils.bookFormat(name));
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/files/entries.csv")
    void filePredicatesRequireTheExpectedRealFileType(String name, boolean folder, boolean image,
                                                       boolean archive, boolean pdf) throws IOException {
        File file = entry(name, folder);
        assertEquals(image, FileUtils.isImage.test(file));
        assertEquals(archive, FileUtils.isZipFile.test(file));
        assertEquals(pdf, FileUtils.isPdf.test(file));
    }

    @Test
    void returnsOnlyNaturallySortedMatchingFiles() throws IOException {
        createFiles();
        assertEquals(expectedNames(), names(FileUtils.getSortedFiles(directory.toFile(), FileUtils.isImage)));
    }

    @Test
    void missingFolderHasNoChildren() {
        assertEquals(List.of(), FileUtils.children(null).toList());
    }

    @Test
    void rejectsFoldersContainingOnlyTextFiles() throws IOException {
        assertFalse(FileUtils.containsImages.test(notesFolder()));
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
