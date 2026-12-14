package org.dustyroom.ui.library;

import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.ShelfCard;
import org.dustyroom.ui.support.library.ShelfData;
import org.junit.jupiter.api.Test;

import java.awt.Point;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JViewport;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LibraryShelfTest {
    private final ShelfData data = json("/ui/shelf.json", ShelfData.class);
    private final List<LibraryWork> works = data.works();
    private final List<Integer> requested = new ArrayList<>();
    private final List<Integer> cancelled = new ArrayList<>();
    private JViewport viewport;
    private LibraryShelf shelf;

    @Test
    void mountsVisibleCardsAndKeepsScrollPositionWhenWorksRefresh() {
        Edt.run(() -> {
            openShelf();
            checkRequests(data.getInitial());
            Point bottom = scrollToLastRow();
            checkRequests(data.getBottom());
            checkCancelledCovers();
            refreshWorks();
            checkRequests(data.getBottom());
            assertEquals(bottom, viewport.getViewPosition());
        });
    }

    private void openShelf() {
        viewport = new JViewport();
        shelf = new LibraryShelf(viewport, this::createCard, work -> cancelled.add(Integer.valueOf(work.getId())));
        viewport.setView(shelf);
        viewport.setSize(data.getViewport());
        refreshWorks();
        assertTrue(cancelled.isEmpty());
    }

    private ShelfCard createCard(LibraryWork work) {
        requested.add(Integer.valueOf(work.getId()));
        return new ShelfCard(work.getId());
    }

    private void refreshWorks() {
        shelf.showWorks(works);
        viewport.doLayout();
    }

    private Point scrollToLastRow() {
        Point bottom = new Point(0, shelf.getHeight() - viewport.getHeight());
        viewport.setViewPosition(bottom);
        return bottom;
    }

    private void checkCancelledCovers() {
        List<Integer> released = cancelled
                .stream()
                .sorted()
                .toList();
        assertEquals(data.getInitial(), released);
    }

    private void checkRequests(List<Integer> expected) {
        assertEquals(expected, requested);
        assertEquals(expected.size(), shelf.getComponentCount());
        requested.clear();
    }
}
