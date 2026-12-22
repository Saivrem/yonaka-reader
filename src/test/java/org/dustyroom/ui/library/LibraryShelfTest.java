package org.dustyroom.ui.library;

import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.ShelfCard;
import org.dustyroom.ui.support.library.ShelfFixture;
import org.junit.jupiter.api.Test;

class LibraryShelfTest extends ShelfFixture {
    @Test
    void checksOnlyMountedWorksIncludingTheAdjacentRow() {
        Edt.run(() -> {
            LibraryShelf<ShelfCard> shelf = openLastRow();

            checkInspectedBottomRow(shelf.mountedWorks());
        });
    }

    @Test
    void mountsVisibleCardsAndKeepsScrollPositionWhenWorksRefresh() {
        Edt.run(() -> {
            LibraryShelf<ShelfCard> shelf = openLastRow();
            refreshWorks(shelf::showWorks);
            checkBottomRow();
        });
    }

    @Test
    void earlierWorksKeepTheVisibleBooksAndTheirCoversAtTheSameOffset() {
        Edt.run(() -> {
            LibraryShelf<ShelfCard> shelf = openLastRow();
            shelf.mergeWorks(worksWithEarlierTitles(), this::checkCard);
            checkRetainedBottomRow();
        });
    }

    @Test
    void replacingTheLastThumbnailReloadsOnlyItsCard() {
        Edt.run(() -> {
            LibraryShelf<ShelfCard> shelf = openLastRow();
            shelf.mergeWorks(worksWithNewThumbnail(), this::checkCard);
            checkLastCoverReplaced();
        });
    }

    private LibraryShelf<ShelfCard> openLastRow() {
        LibraryShelf<ShelfCard> shelf = new LibraryShelf<>(viewport, this::createCard, this::cancelCover);
        mount(shelf);
        refreshWorks(shelf::showWorks);
        checkTopRow();
        scrollToLastRow();
        checkBottomRow();
        return shelf;
    }
}
