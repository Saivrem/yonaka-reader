package org.dustyroom.be.library;

import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.support.books.CoverFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.File;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class CoverImageTest extends CoverFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/covers.csv")
    void picksArtworkWithinTheSelectedScope(String scenario, String example, String root, String expected)
            throws IOException {
        expectDiscovered(example, root, expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/cover-sizes.csv")
    void appliesTheSameBoundsToChosenAndDiscoveredImages(String sample, int width, int height) throws IOException {
        expectSameScale(sample, width, height);
    }

    @Test
    void explicitFirstPageIgnoresNamedArtwork() throws IOException {
        LibraryWork work = work("named-cover");

        expectCover(CoverImage.firstPage(work), "blue.png");
    }

    @Test
    void anArchiveWithAnUnreadablePageHasNoVolumePreview() throws IOException {
        LibrarySource volume = damagedVolume();

        assertNull(CoverImage.forVolume(volume));
    }

    @Test
    void firstPageCannotReadArtworkFromADifferentBookAtTheSamePath() throws IOException {
        LibraryWork original = replacedBook();

        assertNull(CoverImage.firstPage(original));
    }

    @Test
    void automaticDiscoveryRejectsAReplacedBookBeforeChoosingArtwork() throws IOException {
        LibraryWork original = replacedBook();

        assertNull(CoverImage.discover(original));
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void ignoresAnExternalCoverBehindASymbolicLink() throws IOException {
        String archive = archiveWithLinkedCover();

        expectCover(CoverImage.discover(null, archive), "cover.png");
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/invalid-cover.csv")
    void rejectsAnUnreadableOrUnsupportedImage(String example, String expected) throws IOException {
        File file = prepare(example).toFile();
        IllegalArgumentException error = assertThrowsExactly(IllegalArgumentException.class, () -> CoverImage.fromFile(file));
        assertEquals(expected, error.getMessage());
    }
}
