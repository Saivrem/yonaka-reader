package org.dustyroom.ui.loading;

import lombok.Getter;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.view.PageSpread;
import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.ui.navigation.BookNavigator;
import org.dustyroom.ui.rendering.SpreadRenderer;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Immutable presentation choices for a turn. An old read never consults the live cursor. */
final class SpreadLoad {
    @Getter
    private final PageRef first;
    @Getter
    private final PageRef second;
    private final int number;
    @Getter
    private final List<PageRef> pages;
    private final ReadingMode mode;
    private final boolean paired;
    private final boolean shifted;
    private final BookSelection selection;
    private final SpreadRenderer renderer;
    private final long request;
    private final CompletableFuture<BufferedImage> firstImage;
    private final CompletableFuture<BufferedImage> secondImage;

    SpreadLoad(BookNavigator cursor, PageSource source, BookSelection selection, long request,
               PageWindow window, SpreadRenderer renderer) {
        cursor.alignSpread();
        first = cursor.current();
        second = cursor.secondPage();
        number = cursor.getPageIndex() + 1;
        pages = cursor.getPages();
        mode = cursor.getReadingMode();
        paired = cursor.isTwoPageMode();
        shifted = cursor.isShiftedPairing();
        this.selection = selection;
        this.renderer = renderer;
        this.request = request;
        window.select(first, second);
        firstImage = window.load(source, first);
        secondImage = window.load(source, second);
    }

    void cacheIn(BoundedImageCache cache) {
        cache.put(first.getKey(), firstImage.resultNow());
        if (second != null) {
            cache.put(second.getKey(), secondImage.resultNow());
        }
    }

    CompletableFuture<ViewerFrame> fullFrame() {
        return firstImage.thenCombine(secondImage, (a, b) -> frame(renderer.compose(a, b, mode == ReadingMode.MANGA)));
    }

    /** Capture independent reads on the owner thread. No live document escapes to the preview worker. */
    Supplier<ViewerFrame> preview(PageSource source, BooleanSupplier cancelled) {
        Supplier<BufferedImage> firstRead = previewImage(source, first, firstImage, cancelled);
        if (firstRead == null) {
            return null;
        }
        Supplier<BufferedImage> secondRead = second == null ? () -> null : previewImage(source, second, secondImage, cancelled);
        if (secondRead == null) {
            return null;
        }
        PageShape firstSize = source.shape(first);
        PageShape secondSize = second == null ? null : source.shape(second);
        return () -> frame(renderer.compose(firstRead.get(), secondRead.get(), mode == ReadingMode.MANGA, firstSize, secondSize))
                .setPreview(true);
    }

    private Supplier<BufferedImage> previewImage(PageSource source, PageRef page, CompletableFuture<BufferedImage> full,
                                                  BooleanSupplier cancelled) {
        if (full.isDone() && !full.isCompletedExceptionally()) {
            return full::resultNow;
        }
        Supplier<Picture> read = source.detachedPreview(page, cancelled);
        if (read == null) {
            return null;
        }
        return () -> full.isDone() ? full.resultNow() : read.get().getImage();
    }

    private ViewerFrame frame(PageSpread spread) {
        return new ViewerFrame(spread, renderer.buildTitle(first.getMetadata(), second),
                first.getMetadata().getDir(), number, second == null ? number : number + 1,
                pages.size(), paired, mode, first.getKey())
                .setShiftedPairing(shifted)
                .setSelection(selection)
                .setRequestId(request);
    }
}
