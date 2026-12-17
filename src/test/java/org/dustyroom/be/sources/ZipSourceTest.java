package org.dustyroom.be.sources;

import org.dustyroom.support.books.BookFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.io.IOException;

import static org.dustyroom.support.books.BluePage.assertBlue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ZipSourceTest extends BookFixture {
    @Test
    void decodesJfifWithConflictingAdobeColorMarkerInsideZip() throws IOException {
        openBook("archived-jpeg");

        assertBlue(loadInitialPage().getImage());
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Windows locks an open ZIP")
    void reportsWhenTheCurrentArchiveDisappears() throws IOException {
        openBook("one-entry");
        deleteSource();

        expectMissingArchive(assertThrows(PageSourceException.class, reader::volumeFilter));
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void remainsReadableWhenWindowsRefusesToDeleteAnOpenArchive() throws IOException {
        openBook("one-entry");
        expectLocked();

        expectPage("one-entry", loadInitialPage());
        reader.close();
        deleteSource();
    }
}
