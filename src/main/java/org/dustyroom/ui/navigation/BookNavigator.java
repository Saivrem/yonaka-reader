package org.dustyroom.ui.navigation;

import lombok.Getter;
import lombok.Setter;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.direction.Direction;
import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.VolumeBoundary;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** The worker's only reading cursor. Looking up a page for a cover or preview never moves it. */
public final class BookNavigator {
    private final SpreadPlanner planner;
    // A landscape can change the parity of subsequent spreads. Keep the anchors we actually
    // visited so a backward turn does not have to decode the whole preceding volume.
    private final Map<Integer, Integer> previousAnchors = new HashMap<>();
    @Getter
    private final ReadingTarget target;
    private final Function<PageRef, PageShape> shapeOf;
    @Getter
    private final List<PageRef> pages;
    @Getter
    private int pageIndex;
    @Getter
    private boolean twoPageMode;
    @Getter
    private boolean shiftedPairing;
    @Getter
    @Setter
    private ReadingMode readingMode;

    public BookNavigator(ReadingTarget selection, List<PageRef> pages, int initialIndex,
                         ReaderSettings defaults, SpreadPlanner planner, Function<PageRef, PageShape> shapeOf) {
        if (pages.isEmpty()) {
            throw new IllegalStateException(I18n.text("ui.image_source_contains_no_pages"));
        }
        if (initialIndex < 0 || initialIndex >= pages.size()) {
            throw new IllegalStateException(I18n.text("ui.image_source_has_an_invalid_initial_page"));
        }

        this.pages = List.copyOf(pages);
        this.pageIndex = initialIndex;
        target = new ReadingTarget(current().getKey().sourceId(), selection.getChapterId(), selection.getOpeningRoot());
        this.planner = planner;
        this.shapeOf = shapeOf;
        twoPageMode = defaults.isDefaultTwoPageMode();
        readingMode = defaults.getDefaultReadingMode();
    }

    /** Restore display choices even when the user explicitly picked a different page. */
    public void restore(BookState saved, boolean keepSelection) {
        twoPageMode = saved.isTwoPageMode();
        shiftedPairing = saved.isShiftedPairing();
        readingMode = saved.getReadingMode();
        if (keepSelection) {
            return;
        }

        for (int index = 0; index < pages.size(); index++) {
            if (pages.get(index).getKey().pageId().equals(saved.getPageId())) {
                pageIndex = index;
                return;
            }
        }
        pageIndex = Math.clamp(saved.getPageNumber() - 1, 0, pages.size() - 1);
    }

    public PageRef current() {
        return pages.get(pageIndex);
    }

    public PageRef secondPage() {
        return secondPage(pageIndex);
    }

    public void first() {
        pageIndex = 0;
    }

    public void last() {
        pageIndex = pages.size() - 1;
    }

    public void goToPage(int number) {
        if (number < 1 || number > pages.size()) {
            throw new IllegalArgumentException(I18n.text("errors.pageRange", pages.size()));
        }
        pageIndex = number - 1;
    }

    public void toggleTwoPageMode() {
        twoPageMode = !twoPageMode;
    }

    public void shiftPairing() {
        previousAnchors.clear();
        shiftedPairing = !shiftedPairing;
        pageIndex = anchor(pageIndex);
    }

    public void alignSpread() {
        if (twoPageMode && shiftedPairing) {
            pageIndex = anchor(pageIndex);
        }
    }

    /** Returns false at a volume boundary that must be handled without moving the cursor. */
    public boolean turn(Direction direction, VolumeBoundary boundary) {
        if (direction == Direction.NEXT) {
            int next = pageIndex + (secondPage() == null ? 1 : 2);
            if (next < pages.size()) {
                if (twoPageMode && !shiftedPairing) {
                    previousAnchors.put(next, pageIndex);
                }
                pageIndex = next;
            } else if (boundary == VolumeBoundary.WRAP) {
                first();
            } else {
                return false;
            }
        } else if (pageIndex > 0) {
            pageIndex = previousPage();
        } else if (boundary == VolumeBoundary.WRAP) {
            pageIndex = anchor(pages.size() - 1);
        } else {
            return false;
        }
        return true;
    }

    /** Never return the current volume, even when it is the only available one and wrapping is enabled. */
    public ReadingTarget adjacentVolume(BookMap book, Direction direction, boolean wrap) {
        for (int step = 1; step < book.getSize(); step++) {
            int index = book.getCurrentIndex() + direction.getShift() * step;
            if (!wrap && (index < 0 || index >= book.getSize())) {
                break;
            }
            ReadingTarget volume = book.availableVolume(Math.floorMod(index, book.getSize()));
            if (volume != null) {
                return volume;
            }
        }
        return null;
    }

    private int previousPage() {
        int previous = pageIndex - 1;
        if (!twoPageMode || previous == 0) {
            return previous;
        }
        Integer visited = previousAnchors.get(pageIndex);
        if (visited != null) {
            return visited;
        }

        // A restored spread may start on either parity after a landscape. If the preceding
        // portrait would repeat the current page, try to pair it with its own predecessor.
        if (!shiftedPairing && secondPage(previous) != null && secondPage(previous - 1) != null) {
            return previous - 1;
        }
        return anchor(previous);
    }

    private int anchor(int index) {
        return planner.anchor(pages, index, twoPageMode, shiftedPairing, shapeOf);
    }

    private PageRef secondPage(int index) {
        return planner.secondPage(pages, index, twoPageMode, shiftedPairing, shapeOf);
    }
}
