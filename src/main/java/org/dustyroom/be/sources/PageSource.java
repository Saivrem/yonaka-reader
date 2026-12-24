package org.dustyroom.be.sources;

import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.book.Picture;

import java.io.File;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Random access to the pages of one open volume. The caller owns the source. */
public interface PageSource extends AutoCloseable {
    File getVolumeRoot();

    /** Matches compatible volumes, including the current one while it is available. */
    Predicate<File> getVolumeFilter();

    /** Returns the pages in reading order without decoding their images. */
    List<PageRef> getPages();

    /** Returns the zero-based index of an explicitly opened image, or the first page. */
    default int getInitialPageIndex() {
        return 0;
    }

    /** Inspect the dimensions used for pairing without decoding a raster. */
    PageShape shape(PageRef page);

    Picture load(PageRef page);

    default Picture load(PageRef page, int maxWidth, int maxHeight) {
        return load(page);
    }

    /** Captures an independent read that owns its resources and can run after this source closes. */
    Supplier<Picture> detachedLoad(PageRef page);

    /** Allow a long decode to stop at safe checkpoints without interrupting file I/O. */
    default Supplier<Picture> detachedLoad(PageRef page, BooleanSupplier cancelled) {
        return detachedLoad(page, Integer.MAX_VALUE, Integer.MAX_VALUE, cancelled);
    }

    default Supplier<Picture> detachedLoad(PageRef page, int maxWidth, int maxHeight) {
        return detachedLoad(page, maxWidth, maxHeight, () -> false);
    }

    /**
     * Capture a read for a target size. A decoder can retain extra samples for final filtering
     * and stop at safe checkpoints when the request expires.
     */
    default Supplier<Picture> detachedLoad(PageRef page, int maxWidth, int maxHeight, BooleanSupplier cancelled) {
        return detachedLoad(page);
    }

    /**
     * Captures an independent, reduced rendering for display while the full page is loading.
     * Returns null when a source cannot render at a lower resolution. Use {@link #shape(PageRef)}
     * for layout so replacing the preview does not move the page.
     */
    default Supplier<Picture> detachedPreview(PageRef page, BooleanSupplier cancelled) {
        return null;
    }

    /**
     * Returns a lazy playback clip or null if this source does not support animation.
     * @throws PageSourceException if the page belongs to another volume or the document is closed
     */
    AnimationClip animation(PageRef page);

    @Override
    default void close() {
    }
}
