package org.dustyroom.be.iterators;

import org.dustyroom.be.models.book.Picture;
import org.dustyroom.support.books.BookFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.util.function.Supplier;

import static org.dustyroom.support.books.BluePage.assertBlue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ZipIteratorTest extends BookFixture {
    @Test
    void readsOnlyImagesInNaturalCircularOrder() throws IOException {
        openBook("zip");
        expectPages("zip", reader.next(), reader.next(), reader.next(), reader.next(),
                reader.prev(), reader.first(), reader.last());
    }

    @Test
    void detachedReadUsesOriginalVolumeAndReleasesItsArchive() throws IOException {
        openBook("detached");
        Supplier<Picture> read = detachFirstPage();
        selectReplacement();
        reader.init();
        reader.close();

        expectPages("detached", read.get());
        deleteSource();
    }

    @Test
    void initialPreviousReturnsTheLastImage() throws IOException {
        openBook("two-entries");
        expectPages("zipLast", reader.prev());
    }

    @Test
    void keepsNestedEntryMetadata() throws IOException {
        openBook("nested");
        expectPages("nested", reader.next());
    }

    @Test
    void rejectsEmptyArchive() throws IOException {
        expectRejected("empty-zip");
    }

    @Test
    void rejectsCorruptArchive() throws IOException {
        expectRejected("damaged-zip");
    }

    @Test
    void rejectsCorruptImageEntryOnRead() throws IOException {
        openBook("damaged-entry");
        expectFileError(assertThrows(ImageIteratorException.class, reader::next));
    }

    @Test
    void decodesJfifWithConflictingAdobeColorMarkerInsideZip() throws IOException {
        openBook("archived-jpeg");
        assertBlue(reader.next().getImage());
    }

    @Test
    void closeIsIdempotentAndClosedIteratorCannotRead() throws IOException {
        openBook("one-entry");
        expectPages("zipImage", reader.next());

        reader.close();
        reader.close();
        expectClosed();
        deleteSource();
    }

    @Test
    void failedVolumeSwitchLeavesCurrentArchiveUsable() throws IOException {
        openBook("failed-switch");
        expectPages("zipStart", reader.next());
        assertThrows(ImageIteratorException.class, reader::nextVol);
        expectPages("zipStart", reader.next());
    }

    @ParameterizedTest(name = "from {0}")
    @CsvFileSource(resources = "/books/archive-sequences.csv")
    void manualSwitchWrapsWithinTheSelectedArchiveFormatInNaturalOrder(String selected, String expected)
            throws IOException {
        openSibling("archives", selected);

        expectPages(expected, reader.next(), reader.nextVol(), reader.nextVol(), reader.nextVol(), reader.prevVol());
    }

    @Test
    void normalizesRelativeSourcesToStableAbsolutePaths() throws IOException {
        openRelative("one-entry");
        expectFileRoot();
        expectPages("zipImage", reader.next());
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Windows locks an open ZIP")
    void reportsWhenTheCurrentVolumeDisappears() throws IOException {
        openBook("one-entry");
        expectPages("zipImage", reader.next());
        deleteSource();

        expectMissingArchive(assertThrows(ImageIteratorException.class, reader::nextVol));
        assertThrows(ImageIteratorException.class, reader::prevVol);
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void remainsReadableWhenWindowsRefusesToDeleteAnOpenArchive() throws IOException {
        openBook("one-entry");
        expectPages("zipImage", reader.next());
        expectLocked();
        expectPages("zipImage", reader.first());
        reader.close();
        deleteSource();
    }
}
