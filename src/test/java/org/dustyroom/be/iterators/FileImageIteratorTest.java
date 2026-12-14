package org.dustyroom.be.iterators;

import org.dustyroom.support.books.BookFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;

import static org.dustyroom.support.books.BluePage.assertBlue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FileImageIteratorTest extends BookFixture {
    @Test
    void startsAtSelectedFileAndNavigatesInNaturalCircularOrder() throws IOException {
        openBook("pages");
        expectPages("pages", reader.next(), reader.next(), reader.next(), reader.prev(),
                reader.first(), reader.next(), reader.last(), reader.next());
    }

    @ParameterizedTest(name = "before {0} comes {1}")
    @CsvFileSource(resources = "/books/previous.csv")
    void initialPreviousReturnsThePredecessorAndWraps(String selected, String expected) throws IOException {
        open(prepare("two-images").resolveSibling(selected));
        expectPages(expected, reader.prev());
    }

    @Test
    void exposesStableMetadata() throws IOException {
        openBook("one-image");
        expectPages("folderImage", reader.next());
    }

    @Test
    void rejectsEmptySources() throws IOException {
        expectRejected("empty-folder");
    }

    @Test
    void identifiesTheCorruptFile() throws IOException {
        openBook("damaged-image");
        expectFileError(assertThrows(ImageIteratorException.class, reader::next));
    }

    @Test
    void decodesJfifWithConflictingAdobeColorMarker() throws IOException {
        openSample("conflicting-markers.jpg");
        assertBlue(reader.next().getImage());
    }

    @Test
    void switchesBetweenNaturallySortedImageVolumesAndSkipsEmptyDirectories() throws IOException {
        openBook("folders");
        expectPages("folderStart", reader.next());
        expectFolderRoot();
        expectPages("folders", reader.nextVol(), reader.nextVol(), reader.prevVol());
        expectAllImagesPresent();
    }

    @Test
    void failedReinitializationLeavesTheCurrentVolumeUsable() throws IOException {
        openBook("two-images");
        expectPages("firstImage", reader.next());

        selectReplacement();
        assertThrows(ImageIteratorException.class, reader::init);
        expectFolderRoot();
        expectPages("secondImage", reader.next());
    }

    @Test
    void normalizesRelativeSourcesToStableAbsolutePaths() throws IOException {
        openRelative("one-image");
        expectFolderRoot();
        expectPages("folderImage", reader.next());
    }

    @Test
    void reportsWhenTheCurrentVolumeNoLongerContainsImages() throws IOException {
        openBook("one-image");
        expectPages("folderImage", reader.next());

        deleteSource();
        expectFolderError(assertThrows(ImageIteratorException.class, reader::nextVol));
    }
}
