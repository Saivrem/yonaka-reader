package org.dustyroom.ui.library;

import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.LibraryCoverFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

class LibraryCoverTest extends LibraryCoverFixture {
    @BeforeEach
    void cacheInitialCover() throws IOException {
        loadInitial(controller::cover);
    }

    @Test
    void rebuildingTheSameWindowReusesTheDecodedImage() {
        Edt.run(() -> {
            controller.invalidateCovers();
            controller.retainCovers(List.of(work));
        });

        expectReusedCover();
    }

    @Test
    void scrollingPastTheLastRetainedRowReleasesTheImage() {
        Edt.run(() -> controller.cancelCover(work));

        expectReleasedCover();
    }

    @Test
    void replacingTheIdReleasesTheOldCoverAndRetriesMissingImages() throws IOException {
        Edt.run(() -> controller.retainCovers(List.of(replacement)));

        expectReleasedCover();
        expectReplacementAfterRetry();
    }
}
