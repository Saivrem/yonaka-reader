package org.dustyroom.ui.navigation;

import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.sources.PageSourceException;

import java.util.List;
import java.util.function.Function;

public class SpreadPlanner {

    /** Reconstruct an unvisited spread ending just before index, or at the end when wrapping. */
    int previousAnchor(List<PageRef> pages, int index, Function<PageRef, PageShape> shapeOf) {
        return naturalAnchor(pages, index - 1, true, shapeOf);
    }

    /** Unshifted spreads restart at the first portrait after each landscape. */
    private int naturalAnchor(List<PageRef> pages, int index, boolean beforeCursor,
                              Function<PageRef, PageShape> shapeOf) {
        if (index == 0 || shapeOf.apply(pages.get(index)).isLandscape()
                || !isEarlierPortrait(pages.get(index - 1), shapeOf)) {
            return index;
        }
        // Within a portrait run the previous spread must end immediately before the cursor.
        if (beforeCursor && index + 1 < pages.size() && !shapeOf.apply(pages.get(index + 1)).isLandscape()) {
            return index - 1;
        }

        int first = index - 1;
        while (first > 0 && isEarlierPortrait(pages.get(first - 1), shapeOf)) {
            first--;
        }
        return index - (index - first) % 2;
    }

    private static boolean isEarlierPortrait(PageRef page, Function<PageRef, PageShape> shapeOf) {
        try {
            return !shapeOf.apply(page).isLandscape();
        } catch (PageSourceException unavailable) {
            // A broken header ends this run. Actually opening the broken page still reports its error.
            return false;
        }
    }

    public int anchor(List<PageRef> pages, int index, boolean twoPageMode, boolean shiftedPairing,
                      Function<PageRef, PageShape> shapeOf) {
        if (!twoPageMode || index == 0) {
            return index;
        }
        if (!shiftedPairing) {
            return naturalAnchor(pages, index, false, shapeOf);
        }
        return secondPage(pages, index - 1, true, true, shapeOf) == null ? index : index - 1;
    }

    public PageRef secondPage(List<PageRef> pages, int anchorIndex, boolean twoPageMode, boolean shiftedPairing,
                              Function<PageRef, PageShape> shapeOf) {
        if (!twoPageMode || pages.size() < 2 || anchorIndex + 1 >= pages.size()) {
            return null;
        }
        if (shiftedPairing && anchorIndex % 2 == 0) {
            return null;
        }
        PageRef current = pages.get(anchorIndex);
        PageRef next = pages.get(anchorIndex + 1);
        return !shapeOf.apply(current).isLandscape() && !shapeOf.apply(next).isLandscape() ? next : null;
    }
}
