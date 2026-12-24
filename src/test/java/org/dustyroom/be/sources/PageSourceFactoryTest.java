package org.dustyroom.be.sources;

import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.support.books.BookFixture;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;

import static org.dustyroom.support.books.BluePage.assertBlue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PageSourceFactoryTest extends BookFixture {
    @ParameterizedTest(name = "{0} starts at {1}")
    @CsvFileSource(resources = "/books/contents.csv")
    void indexesOnlyReadablePagesInNaturalOrder(String example, int initialIndex) throws IOException {
        openBook(example);

        expectContents(example, initialIndex);
    }

    @ParameterizedTest(name = "Dimensions of {0}")
    @CsvFileSource(resources = "/books/page-shapes.csv")
    void reportsPageDimensionsBeforeLoadingPixels(String example, int width, int height) throws IOException {
        openBook(example);

        expectInitialShape(width, height);
    }

    @ParameterizedTest(name = "Conflicting JPEG markers in {0}")
    @CsvFileSource(resources = "/books/jpeg-sources.csv")
    void decodesJfifWithConflictingAdobeColorMarker(String source) throws IOException {
        openVolume(source);

        assertBlue(loadInitialPage().getImage());
    }

    @ParameterizedTest(name = "{0} and {1}")
    @CsvFileSource(resources = "/books/compatible.csv")
    void filterAcceptsOnlyCompatibleVolumesInAMixedFolder(String first, String second) throws IOException {
        openVolume(first);

        expectCompatibleVolumes(first, second);
    }

    @ParameterizedTest(name = "{0} rejects a page of {1}")
    @CsvFileSource(resources = "/books/compatible.csv")
    void rejectsForeignPagesEvenFromAnotherVolumeOfTheSameType(String first, String second) throws IOException {
        openVolume(first);

        expectForeignPageRejected(second);
    }

    @ParameterizedTest(name = "Reject source {0}")
    @CsvFileSource(resources = "/books/rejected.csv")
    void identifiesAnUnsupportedEmptyOrDamagedSource(String example) throws IOException {
        expectRejected(example);
    }

    @ParameterizedTest(name = "Reject page in {0}")
    @CsvFileSource(resources = "/books/damaged-pages.csv")
    void reportsCorruptImageDataWhenThePageIsRead(String example) throws IOException {
        openBook(example);

        expectFileError(assertThrows(PageSourceException.class, this::loadInitialPage));
    }

    @ParameterizedTest(name = "No extra pass for {0}")
    @CsvFileSource(resources = "/books/damaged-pages.csv")
    void skipsReadingPreviewForRasterSourcesWithoutDecodingThem(String example) throws IOException {
        openBook(example);

        assertNull(reader.detachedPreview(reader.getPages().getFirst(), () -> false));
    }

    @ParameterizedTest(name = "Detached read of {0}")
    @CsvFileSource(resources = "/books/relative.csv")
    void detachedReadKeepsTheNormalizedSourceAfterClose(String example, String root) throws IOException {
        openRelative(example);
        expectRoot(root);

        detachAndClose();

        expectDetachedPage(example);
        deleteSource();
    }

    @ParameterizedTest(name = "Replacement of {0} at the same path")
    @CsvFileSource(resources = "/books/documents.csv")
    void detachedReadRejectsAReplacementDocument(String example) throws IOException {
        openBook(example);
        detachAndClose();

        replaceDocument();

        expectChangedDocument();
        deleteSource();
    }

    @ParameterizedTest(name = "Modification of the linked {0} document")
    @CsvFileSource(resources = "/books/documents.csv")
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void detachedReadChecksTheTargetOfAnExplicitLink(String example) throws IOException {
        openLinkedDocument(example);
        detachAndClose();

        changeDocumentTime();

        expectChangedDocument();
    }

    @ParameterizedTest(name = "Close twice for {0}")
    @CsvFileSource(resources = "/books/documents.csv")
    void closingADocumentTwiceReleasesItAndPreventsNewReads(String example) throws IOException {
        openBook(example);
        PageRef page = reader.getPages().getFirst();

        reader.close();
        reader.close();

        expectUnreadable(page);
        deleteSource();
    }
}
