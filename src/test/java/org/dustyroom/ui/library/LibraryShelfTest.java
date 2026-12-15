package org.dustyroom.ui.library;

import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.ShelfFixture;
import org.junit.jupiter.api.Test;

class LibraryShelfTest extends ShelfFixture {
    @Test
    void mountsVisibleCardsAndKeepsScrollPositionWhenWorksRefresh() {
        Edt.run(() -> {
            LibraryShelf shelf = new LibraryShelf(viewport, this::createCard, this::cancelCover);
            mount(shelf);
            refreshWorks(shelf::showWorks);
            checkTopRow();
            scrollToLastRow();
            checkBottomRow();
            refreshWorks(shelf::showWorks);
            checkBottomRow();
        });
    }
}
