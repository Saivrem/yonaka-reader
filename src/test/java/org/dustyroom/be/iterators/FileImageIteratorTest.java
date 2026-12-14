package org.dustyroom.be.iterators;

import org.dustyroom.be.models.book.Picture;
import org.dustyroom.support.books.BookFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.dustyroom.support.books.BluePage.assertBlue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileImageIteratorTest extends BookFixture {
    @Test
    void startsAtSelectedFileAndNavigatesInNaturalCircularOrder() throws IOException {
        open(prepare("pages"));
        assertPage("page2.PNG", reader.next());
        assertPage("page10.png", reader.next());
        assertPage("page1.png", reader.next());
        assertPage("page10.png", reader.prev());
        assertPage("page1.png", reader.first());
        assertPage("page2.PNG", reader.next());
        assertPage("page10.png", reader.last());
        assertPage("page1.png", reader.next());
    }

    @ParameterizedTest(name = "before {0} comes {1}")
    @CsvFileSource(resources = "/books/previous.csv")
    void initialPreviousReturnsThePredecessorAndWraps(String selected, String expected) throws IOException {
        open(folder("volume", "page1.png", "page2.png").resolve(selected));
        assertPage(expected, reader.prev());
    }

    @Test
    void exposesStableMetadata() throws IOException {
        Path volume = folder("volume", "page.png");
        open(volume.resolve("page.png"));

        Picture picture = reader.next();
        assertPicture("volume", "page.png", picture);
        assertEquals(volume.toFile(), picture.getMetadata().getDir());
    }

    @Test
    void rejectsEmptySources() throws IOException {
        Path empty = folder("empty");
        assertThrows(ImageIteratorException.class, () -> open(empty));
    }

    @Test
    void identifiesTheCorruptFile() throws IOException {
        Path broken = corrupt("broken.JPG");
        open(broken);
        assertEquals(broken.toFile(), assertThrows(ImageIteratorException.class, reader::next).getSource());
    }

    @Test
    void decodesJfifWithConflictingAdobeColorMarker() throws IOException {
        open(sample("conflicting-markers.jpg"));
        assertBlue(reader.next().getImage());
    }

    @Test
    void switchesBetweenNaturallySortedImageVolumesAndSkipsEmptyDirectories() throws IOException {
        open(prepare("folders"));
        assertPicture("volume2", "page.png", reader.next());
        assertEquals(directory.resolve("volume2").toFile(), reader.getVolumeRoot());
        assertPicture("volume10", "page.png", reader.nextVol());
        assertPicture("volume1", "page.png", reader.nextVol());
        assertPicture("volume10", "page.png", reader.prevVol());
        assertTrue(Files.exists(directory.resolve("volume1/page.png")));
    }

    @Test
    void failedReinitializationLeavesTheCurrentVolumeUsable() throws IOException {
        Path volume = folder("volume", "page1.png", "page2.png");
        open(volume.resolve("page1.png"));
        assertPage("page1.png", reader.next());

        reader.setFile(folder("empty").toFile());
        assertThrows(ImageIteratorException.class, reader::init);
        assertEquals(volume.toFile(), reader.getVolumeRoot());
        assertPage("page2.png", reader.next());
    }

    @Test
    void normalizesRelativeSourcesToStableAbsolutePaths() throws IOException {
        Path volume = folder("volume", "page.png");
        openRelative(volume.resolve("page.png"));
        assertTrue(reader.getVolumeRoot().isAbsolute());
        assertEquals(volume.toFile(), reader.getVolumeRoot());
        assertPage("page.png", reader.next());
    }

    @Test
    void reportsWhenTheCurrentVolumeNoLongerContainsImages() throws IOException {
        Path volume = folder("volume", "page.png");
        Path page = volume.resolve("page.png");
        open(page);
        assertPage("page.png", reader.next());

        Files.delete(page);
        assertEquals(volume.toFile(), assertThrows(ImageIteratorException.class, reader::nextVol).getSource());
    }
}
