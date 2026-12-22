package org.dustyroom.ui.library;

import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.LibraryCoverFixture;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class LibraryCoverTest extends LibraryCoverFixture {
    @Test
    void rebuildingTheSameWindowReusesTheDecodedImage() throws Exception {
        BufferedImage initial = loadInitial(controller::cover);

        Edt.run(() -> {
            controller.invalidateCovers();
            controller.retainCovers(List.of(work));
        });

        assertSame(initial, load(work, controller::cover));
    }

    @Test
    void scrollingPastTheLastRetainedRowReleasesTheImage() throws Exception {
        loadInitial(controller::cover);

        Edt.run(() -> controller.cancelCover(work));

        assertNull(load(work, controller::cover));
    }

    @Test
    void replacingTheIdReleasesTheOldCoverAndRetriesMissingImages() throws Exception {
        loadInitial(controller::cover);

        Edt.run(() -> controller.retainCovers(List.of(replacement)));

        assertNull(load(replacement, controller::cover));
        assertNull(load(work, controller::cover));
        save(replacement);
        assertNotNull(load(replacement, controller::cover));
    }
}
