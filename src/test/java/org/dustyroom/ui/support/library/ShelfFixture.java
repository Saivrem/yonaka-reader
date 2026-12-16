package org.dustyroom.ui.support.library;

import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.ui.support.Edt;

import java.awt.Point;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.JPanel;
import javax.swing.JViewport;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class ShelfFixture {
    private final ShelfData data = json("/ui/shelf.json", ShelfData.class);
    private final List<LibraryWork> works = data.works();
    private final List<Integer> requested = new ArrayList<>();
    private final List<Integer> cancelled = new ArrayList<>();
    protected final JViewport viewport = Edt.call(JViewport::new);
    private JPanel shelf;
    private Point bottom;

    protected void mount(JPanel shelf) {
        this.shelf = shelf;
        viewport.setView(shelf);
        viewport.setSize(data.getViewport());
    }

    protected void checkTopRow() {
        assertTrue(cancelled.isEmpty());
        checkRequests(data.getInitial());
    }

    protected void checkBottomRow() {
        checkRequests(data.getBottom());
        checkCancelledCovers();
        assertEquals(bottom, viewport.getViewPosition());
    }

    protected List<LibraryWork> worksWithEarlierTitles() {
        return data.worksWithEarlierTitles();
    }

    protected void checkCard(ShelfCard card, LibraryWork work) {
        assertEquals(work.getId(), Integer.toString(card.getWorkId()));
    }

    protected void checkRetainedBottomRow() {
        viewport.doLayout();
        assertEquals(shelf.getHeight() - viewport.getHeight(), viewport.getViewPosition().y);
        assertEquals(List.of(), requested, "No repeated cover requests");
        checkMounted(data.getBottom());
        checkCancelledCovers();
    }

    protected void cancelCover(LibraryWork work) {
        cancelled.add(Integer.valueOf(work.getId()));
    }

    protected ShelfCard createCard(LibraryWork work) {
        requested.add(Integer.valueOf(work.getId()));
        return new ShelfCard(work.getId());
    }

    protected void refreshWorks(Consumer<List<LibraryWork>> showWorks) {
        showWorks.accept(works);
        viewport.doLayout();
    }

    protected void scrollToLastRow() {
        bottom = new Point(0, shelf.getHeight() - viewport.getHeight());
        viewport.setViewPosition(bottom);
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
        checkMounted(expected);
        requested.clear();
    }

    private void checkMounted(List<Integer> expected) {
        List<Integer> mounted = Arrays.stream(shelf.getComponents())
                .map(ShelfCard.class::cast)
                .map(ShelfCard::getWorkId)
                .toList();
        assertEquals(expected, mounted, "Mounted works");
    }
}
