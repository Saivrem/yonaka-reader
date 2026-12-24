package org.dustyroom.ui.navigation;

import lombok.Getter;
import lombok.Setter;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.direction.Direction;
import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.VolumeBoundary;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** The worker's only reading cursor. Looking up a page for a cover or preview never moves it. */
public final class BookNavigator {
    private final SpreadPlanner planner;
    private final Map<PageKey, PageShape> shapes = new HashMap<>();
    // Remember actual spreads, including pairs started by an explicit page selection.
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
        target = selection.withSourceId(current().getKey().sourceId());
        this.planner = planner;
        this.shapeOf = page -> shapes.computeIfAbsent(page.getKey(), _ -> shapeOf.apply(page));
        twoPageMode = defaults.isDefaultTwoPageMode();
        readingMode = defaults.getDefaultReadingMode();
    }

    /**
     * Restore display choices even when the user explicitly picked a different page.
     * @throws IllegalStateException if a saved shelf page is missing and needs reimport
     */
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
        if (target.getChapterId() != null) {
            // Saving an approximate match would hide the lost page from reimport.
            throw new IllegalStateException(I18n.text("ui.moved_missing_or_unavailable"));
        }
        pageIndex = Math.clamp(saved.getPageNumber() - 1, 0, pages.size() - 1);
    }

    public PageRef current() {
        return pages.get(pageIndex);
    }

    public PageRef secondPage() {
        return planner.secondPage(pages, pageIndex, twoPageMode, shiftedPairing, shapeOf);
    }

    public void rememberShape(PageRef page, PageShape shape) {
        shapes.put(page.getKey(), shape);
    }

    /** Record only displayed spreads. Failed turns must not change the return path. */
    public void rememberSpread(int lastPage) {
        if (shiftedPairing) {
            previousAnchors.clear();
        } else if (twoPageMode) {
            previousAnchors.put(lastPage, pageIndex);
        }
    }

    /** Keep all cursor settings together when a frame cannot be rendered. */
    public void navigate(Runnable command) {
        Runnable restore = checkpoint();
        try {
            command.run();
        } catch (RuntimeException failure) {
            restore.run();
            throw failure;
        }
    }

    /** Restore the last successfully rendered cursor after an asynchronous read fails. */
    public Runnable checkpoint() {
        int index = pageIndex;
        boolean paired = twoPageMode;
        boolean shifted = shiftedPairing;
        ReadingMode mode = readingMode;
        return () -> {
            pageIndex = index;
            twoPageMode = paired;
            shiftedPairing = shifted;
            readingMode = mode;
        };
    }

    /** Plan both adjacent positions with the same pairing and boundary rules as a turn. */
    public Set<PageRef> window(VolumeBoundary boundary, Direction preferred) {
        Set<PageRef> window = new LinkedHashSet<>();
        addSpread(window);
        addNeighbor(window, preferred, boundary);
        addNeighbor(window, preferred == Direction.NEXT ? Direction.PREV : Direction.NEXT, boundary);
        return window;
    }

    private void addNeighbor(Set<PageRef> window, Direction direction, VolumeBoundary boundary) {
        int saved = pageIndex;
        try {
            if (turn(direction, boundary)) {
                alignSpread();
                addSpread(window);
            }
        } catch (RuntimeException unavailable) {
            // A broken adjacent header must not fail the displayed spread.
        } finally {
            pageIndex = saved;
        }
    }

    private void addSpread(Set<PageRef> window) {
        window.add(current());
        PageRef facing = secondPage();
        if (facing != null) {
            window.add(facing);
        }
    }

    public void first() {
        pageIndex = 0;
    }

    public void last() {
        pageIndex = pages.size() - 1;
    }

    public void lastSpread() {
        pageIndex = previousPage(pages.size());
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
            if (next == pages.size() && boundary != VolumeBoundary.WRAP) {
                return false;
            }
            pageIndex = next % pages.size();
        } else {
            if (pageIndex == 0 && boundary != VolumeBoundary.WRAP) {
                return false;
            }
            pageIndex = previousPage(pageIndex == 0 ? pages.size() : pageIndex);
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

    private int previousPage(int end) {
        int previous = end - 1;
        if (!twoPageMode) {
            return previous;
        }
        if (shiftedPairing) {
            return anchor(previous);
        }
        Integer visited = previousAnchors.get(end);
        return visited != null ? visited : planner.previousAnchor(pages, end, shapeOf);
    }

    private int anchor(int index) {
        return planner.anchor(pages, index, twoPageMode, shiftedPairing, shapeOf);
    }
}
