package org.dustyroom.ui.loading;

import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.view.PageSpread;
import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.ui.navigation.BookNavigator;
import org.dustyroom.ui.rendering.SpreadRenderer;

import java.awt.image.BufferedImage;
import java.util.concurrent.CompletableFuture;

/** Immutable presentation choices for a turn. An old read never consults the live cursor. */
final class SpreadLoad {
    private final PageRef first;
    private final PageRef second;
    private final int number;
    private final int count;
    private final ReadingMode mode;
    private final boolean paired;
    private final boolean shifted;
    private final BookSelection selection;
    private final SpreadRenderer renderer;
    private final CompletableFuture<BufferedImage> firstImage;
    private final CompletableFuture<BufferedImage> secondImage;

    SpreadLoad(BookNavigator cursor, PageSource source, BookSelection selection, PageReads reads,
               SpreadRenderer renderer, boolean opening) {
        cursor.alignSpread();
        first = cursor.current();
        second = cursor.secondPage();
        number = cursor.getPageIndex() + 1;
        count = cursor.getPages().size();
        mode = cursor.getReadingMode();
        paired = cursor.isTwoPageMode();
        shifted = cursor.isShiftedPairing();
        this.selection = selection;
        this.renderer = renderer;
        reads.select(source, number - 1, second != null);
        firstImage = reads.load(source, first, opening);
        secondImage = reads.load(source, second, opening);
    }

    void remember(BookNavigator cursor, BoundedImageCache cache) {
        rememberPage(cursor, cache, first, firstImage.resultNow());
        if (second != null) {
            rememberPage(cursor, cache, second, secondImage.resultNow());
        }
    }

    private void rememberPage(BookNavigator cursor, BoundedImageCache cache, PageRef page, BufferedImage image) {
        cursor.rememberShape(page, PageShape.from(image));
        cache.put(page.getKey(), image);
    }

    CompletableFuture<ViewerFrame> fullFrame() {
        return firstImage.thenCombine(secondImage, (a, b) -> frame(renderer.compose(a, b, mode == ReadingMode.MANGA)));
    }

    private ViewerFrame frame(PageSpread spread) {
        return new ViewerFrame(spread, renderer.buildTitle(first.getMetadata(), second),
                first.getMetadata().getDir(), number, second == null ? number : number + 1,
                count, paired, mode, first.getKey())
                .setShiftedPairing(shifted)
                .setSelection(selection);
    }
}
