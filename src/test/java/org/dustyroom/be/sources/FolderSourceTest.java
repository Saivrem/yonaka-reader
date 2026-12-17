package org.dustyroom.be.sources;

import org.dustyroom.support.books.BookFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;

import static org.dustyroom.support.books.BluePage.assertBlue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FolderSourceTest extends BookFixture {
    @Test
    void folderWithImagesOnlyInSubfoldersIsNotAReadableVolume() throws IOException {
        Path chapter = prepare("chapter");

        assertThrows(PageSourceException.class, () -> open(directory));
        open(chapter);
        expectSinglePageFrom(chapter);
    }

    @Test
    void decodesJfifWithConflictingAdobeColorMarker() throws IOException {
        openSample("conflicting-markers.jpg");

        assertBlue(loadInitialPage().getImage());
    }

    @Test
    void noticesWhenTheCurrentFolderLosesItsLastImage() throws IOException {
        openBook("one-image");

        deleteSource();

        expectRootUnavailable();
    }
}
