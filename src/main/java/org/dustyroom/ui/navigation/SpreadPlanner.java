package org.dustyroom.ui.navigation;

import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

public class SpreadPlanner {

    /** Reconstruct an unshifted spread when a backward turn has no recorded starting page. */
    int previousAnchor(List<PageRef> pages, int index, Function<PageRef, PageShape> shapeOf) {
        int last = index - 1;
        if (last == 0 || !shouldPair(shapeOf.apply(pages.get(last)), () -> shapeOf.apply(pages.get(last - 1)))) {
            return last;
        }
        if (!shapeOf.apply(pages.get(index)).isLandscape()) {
            return last - 1;
        }

        // A landscape ends a run of portraits. An odd run ends with one unpaired page.
        int first = last - 1;
        while (first > 0 && !shapeOf.apply(pages.get(first - 1)).isLandscape()) {
            first--;
        }
        return (index - first) % 2 == 0 ? last - 1 : last;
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
        return shouldPair(shapeOf.apply(current), () -> shapeOf.apply(next)) ? next : null;
    }

    public boolean startsPair(int pageIndex, boolean shifted) {
        int first = shifted ? 1 : 0;
        return pageIndex % 2 == first;
    }

    public boolean shouldPair(PageShape currentPage, Supplier<PageShape> nextPage) {
        return !currentPage.isLandscape() && !nextPage.get().isLandscape();
    }

}
