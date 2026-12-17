package org.dustyroom.ui.navigation;

import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.sources.PageSourceException;

import java.util.List;
import java.util.function.Function;

public class SpreadPlanner {

    /** Reconstruct an unvisited spread ending just before index, or at the end when wrapping. */
    int previousAnchor(List<PageRef> pages, int index, Function<PageRef, PageShape> shapeOf) {
        int last = index - 1;
        if (last == 0 || shapeOf.apply(pages.get(last)).isLandscape()
                || !isEarlierPortrait(pages.get(last - 1), shapeOf)) {
            return last;
        }
        if (index < pages.size() && !shapeOf.apply(pages.get(index)).isLandscape()) {
            return last - 1;
        }

        // A portrait run can end with a single page only at a landscape or the end of the volume.
        int first = last - 1;
        while (first > 0 && isEarlierPortrait(pages.get(first - 1), shapeOf)) {
            first--;
        }
        return (index - first) % 2 == 0 ? last - 1 : last;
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
        if (index == 0 || startsPair(index, shiftedPairing)) {
            return index;
        }
        return secondPage(pages, index - 1, twoPageMode, shiftedPairing, shapeOf) == null ? index : index - 1;
    }

    public PageRef secondPage(List<PageRef> pages, int anchorIndex, boolean twoPageMode, boolean shiftedPairing,
                              Function<PageRef, PageShape> shapeOf) {
        if (!twoPageMode || pages.size() < 2 || anchorIndex + 1 >= pages.size()) {
            return null;
        }
        if (shiftedPairing && !startsPair(anchorIndex, true)) {
            return null;
        }
        PageRef current = pages.get(anchorIndex);
        PageRef next = pages.get(anchorIndex + 1);
        return !shapeOf.apply(current).isLandscape() && !shapeOf.apply(next).isLandscape() ? next : null;
    }

    public boolean startsPair(int pageIndex, boolean shifted) {
        int first = shifted ? 1 : 0;
        return pageIndex % 2 == first;
    }
}
