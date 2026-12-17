package org.dustyroom.ui.library;

import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.ui.components.BookCard;
import org.dustyroom.ui.components.BookCardGrid;

import javax.swing.*;
import java.awt.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/** Reserves space for the whole collection and mounts cards around the viewport. */
final class LibraryShelf<T extends BookCard> extends JPanel {
    private final JViewport viewport;
    private final Function<LibraryWork, T> createCard;
    private final Consumer<LibraryWork> cancelCover;
    private Map<Integer, T> cards = new HashMap<>();
    private List<LibraryWork> works = List.of();
    private Dimension coverSize = new Dimension();

    LibraryShelf(JViewport viewport, Function<LibraryWork, T> createCard, Consumer<LibraryWork> cancelCover) {
        super(null);
        this.viewport = viewport;
        this.createCard = createCard;
        this.cancelCover = cancelCover;
        viewport.addChangeListener(_ -> updateCards());
    }

    void showWorks(List<LibraryWork> works) {
        removeAll();
        cards.clear();
        this.works = works;
        updateCards();
    }

    void mergeWorks(List<LibraryWork> updated, BiConsumer<T, LibraryWork> refresh) {
        Map<String, Integer> positions = new HashMap<>();
        for (int index = 0; index < updated.size(); index++) {
            positions.put(updated.get(index).getId(), index);
        }

        Point position = anchoredPosition(positions);
        Map<Integer, T> retained = new HashMap<>();
        cards.forEach((index, card) -> {
            LibraryWork previous = works.get(index);
            Integer next = positions.get(previous.getId());
            if (next == null || !sameCover(previous, updated.get(next))) {
                remove(card);
                cancelCover.accept(previous);
                return;
            }
            retained.put(next, card);
            refresh.accept(card, updated.get(next));
        });
        cards = retained;
        works = updated;
        viewport.setViewPosition(position);
        updateCards();
    }

    private Point anchoredPosition(Map<String, Integer> positions) {
        Point position = viewport.getViewPosition();
        int columns = BookCardGrid.columns(viewport.getWidth());
        int height = rowHeight();
        int first = position.y / height * columns;
        if (position.y > 0 && first < works.size()) {
            Integer next = positions.get(works.get(first).getId());
            if (next != null) {
                position.y = next / columns * height + position.y % height;
            }
        }
        return position;
    }

    private static boolean sameCover(LibraryWork previous, LibraryWork updated) {
        if (previous.isCustomCover() || updated.isCustomCover()) {
            return previous.isCustomCover() && updated.isCustomCover();
        }
        return previous.getChapters().getFirst().getId().equals(updated.getChapters().getFirst().getId());
    }

    private int rowHeight() {
        return coverSize.height + BookCard.HEIGHT_BELOW_COVER + BookCardGrid.GAP;
    }

    private void updateCards() {
        Rectangle view = viewport.getViewRect();
        int columns = BookCardGrid.columns(view.width);
        Dimension size = BookCardGrid.coverSize(view.width, view.height, 6);
        boolean resized = !size.equals(coverSize);
        coverSize = size;
        int rowHeight = rowHeight();
        int rows = Math.ceilDiv(works.size(), columns);
        Dimension extent = new Dimension(view.width, Math.max(0, rows * rowHeight - BookCardGrid.GAP));
        if (!extent.equals(getPreferredSize())) {
            setPreferredSize(extent);
        }

        if (view.width <= 0 || view.height <= 0) {
            return;
        }
        int start = Math.max(0, view.y / rowHeight - 1) * columns;
        int end = Math.min(works.size(), (Math.ceilDiv(view.y + view.height, rowHeight) + 1) * columns);
        cards.entrySet().removeIf(entry -> {
            int index = entry.getKey();
            if (index >= start && index < end) {
                return false;
            }
            remove(entry.getValue());
            cancelCover.accept(works.get(index));
            return true;
        });

        int width = (view.width - (columns - 1) * BookCardGrid.GAP) / columns;
        for (int index = start; index < end; index++) {
            T card = cards.get(index);
            if (card == null) {
                card = createCard.apply(works.get(index));
                cards.put(index, card);
                add(card);
                card.setCoverSize(size);
            } else if (resized) {
                card.setCoverSize(size);
            }
            card.setBounds(index % columns * (width + BookCardGrid.GAP), index / columns * rowHeight,
                    width, rowHeight - BookCardGrid.GAP);
        }
        repaint();
    }
}
