package org.dustyroom.be.iterators;

import org.dustyroom.be.models.book.Picture;
import org.dustyroom.support.books.BookFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Supplier;

import static org.dustyroom.support.books.BluePage.assertBlue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZipIteratorTest extends BookFixture {
    @Test
    void readsOnlyImagesInNaturalCircularOrder() throws IOException {
        open(prepare("zip"));
        assertPage("page1.png", reader.next());
        assertPage("page2.jpg", reader.next());
        assertPage("page10.PNG", reader.next());
        assertPage("page1.png", reader.next());
        assertPage("page10.PNG", reader.prev());
        assertPage("page1.png", reader.first());
        assertPage("page10.PNG", reader.last());
    }

    @Test
    void detachedReadUsesOriginalVolumeAndReleasesItsArchive() throws IOException {
        Path original = archive("first.zip", "first.png");
        open(original);
        Supplier<Picture> read = reader.detachedLoad(reader.pages().getFirst());
        reader.setFile(archive("second.zip", "second.png").toFile());
        reader.init();
        reader.close();

        assertPicture("first.zip", "first.png", read.get());
        Files.delete(original);
    }

    @Test
    void initialPreviousReturnsTheLastImage() throws IOException {
        open(archive("volume.zip", "page1.png", "page2.png"));
        assertPage("page2.png", reader.prev());
    }

    @Test
    void keepsNestedEntryMetadata() throws IOException {
        open(archive("volume.zip", "chapter2/page01.png"));
        Picture picture = reader.next();
        assertPicture("volume.zip", "chapter2/page01.png", picture);
        assertEquals(directory.toFile(), picture.getMetadata().getDir());
    }

    @Test
    void rejectsEmptyArchive() throws IOException {
        Path empty = archive("empty.zip");
        assertThrows(ImageIteratorException.class, () -> open(empty));
    }

    @Test
    void rejectsCorruptArchive() throws IOException {
        Path broken = corrupt("corrupt.zip");
        assertThrows(ImageIteratorException.class, () -> open(broken));
    }

    @Test
    void rejectsCorruptImageEntryOnRead() throws IOException {
        open(sampleArchive("bad-image.zip", Map.of("page.jpg", "broken.txt")));
        assertThrows(ImageIteratorException.class, reader::next);
    }

    @Test
    void decodesJfifWithConflictingAdobeColorMarkerInsideZip() throws IOException {
        open(sampleArchive("volume.zip", Map.of("page.jpg", "conflicting-markers.jpg")));
        assertBlue(reader.next().getImage());
    }

    @Test
    void closeIsIdempotentAndClosedIteratorCannotRead() throws IOException {
        Path zip = archive("volume.zip", "page.png");
        open(zip);
        reader.close();
        reader.close();

        assertThrows(ImageIteratorException.class, reader::next);
        assertThrows(ImageIteratorException.class, reader::init);
        assertThrows(ImageIteratorException.class, reader::nextVol);
        assertThrows(ImageIteratorException.class, () -> reader.setFile(zip.toFile()));
    }

    @Test
    void failedVolumeSwitchLeavesCurrentArchiveUsable() throws IOException {
        open(prepare("failed-switch"));
        assertPicture("volume1.zip", "page.png", reader.next());
        assertThrows(ImageIteratorException.class, reader::nextVol);
        assertPicture("volume1.zip", "page.png", reader.next());
    }

    @Test
    void switchesVolumesCaseInsensitivelyInNaturalOrder() throws IOException {
        open(prepare("archives"));
        assertPicture("volume1.zip", "one.png", reader.next());
        assertPicture("volume2.ZIP", "two.png", reader.nextVol());
        assertPicture("volume10.zip", "ten.png", reader.nextVol());
        assertPicture("volume1.zip", "one.png", reader.nextVol());
        assertPicture("volume10.zip", "ten.png", reader.prevVol());
    }

    @Test
    void normalizesRelativeSourcesToStableAbsolutePaths() throws IOException {
        Path zip = archive("volume.zip", "page.png");
        openRelative(zip);
        assertTrue(reader.getVolumeRoot().isAbsolute());
        assertEquals(zip.toFile(), reader.getVolumeRoot());
        assertEquals(directory.toFile(), reader.next().getMetadata().getDir());
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Windows locks an open ZIP")
    void reportsWhenTheCurrentVolumeDisappears() throws IOException {
        Path zip = archive("volume.zip", "page.png");
        open(zip);
        assertPage("page.png", reader.next());
        Files.delete(zip);

        ImageIteratorException error = assertThrows(ImageIteratorException.class, reader::nextVol);
        assertEquals("Current ZIP source is no longer available", error.getMessage());
        assertEquals(zip.toFile(), error.getSource());
        assertThrows(ImageIteratorException.class, reader::prevVol);
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void remainsReadableWhenWindowsRefusesToDeleteAnOpenArchive() throws IOException {
        Path zip = archive("volume.zip", "page.png");
        open(zip);
        assertPage("page.png", reader.next());
        assertThrows(FileSystemException.class, () -> Files.delete(zip));
        assertTrue(Files.exists(zip));
        assertPage("page.png", reader.first());
        reader.close();

        Files.delete(zip);
        assertFalse(Files.exists(zip));
    }

    @Test
    void closingReleasesTheArchiveForDeletion() throws IOException {
        Path zip = archive("volume.zip", "page.png");
        open(zip);
        assertPage("page.png", reader.next());
        reader.close();

        Files.delete(zip);
        assertFalse(Files.exists(zip));
    }
}
