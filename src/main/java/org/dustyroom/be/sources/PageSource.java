package org.dustyroom.be.sources;

import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.book.Picture;

import java.awt.image.BufferedImage;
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

    /** Reuse an already displayed first page for a cover, or return null to use normal artwork discovery. */
    default BufferedImage coverFromFirstPage(BufferedImage firstPage) {
        return null;
    }

    /** True when previews and full pages compete for the same single rendering thread. */
    default boolean isRenderingSerialized() {
        return false;
    }

    /** Captures an independent read that owns its resources and can run after this source closes. */
    Supplier<Picture> detachedLoad(PageRef page);

    /** Allow a long decode to stop at safe checkpoints without interrupting file I/O. */
    default Supplier<Picture> detachedLoad(PageRef page, BooleanSupplier cancelled) {
        return detachedLoad(page);
    }

    default Supplier<Picture> detachedLoad(PageRef page, int maxWidth, int maxHeight) {
        return detachedLoad(page);
    }

    /** Let a bounded preview stop when it has left the visible thumbnail range. */
    default Supplier<Picture> detachedLoad(PageRef page, int maxWidth, int maxHeight, BooleanSupplier cancelled) {
        return detachedLoad(page, maxWidth, maxHeight);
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
