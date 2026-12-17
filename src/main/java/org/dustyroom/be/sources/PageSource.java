package org.dustyroom.be.sources;

import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.book.Picture;

import java.io.File;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Random access to the pages of one open volume. The caller owns the source. */
public interface PageSource extends AutoCloseable {
    File getVolumeRoot();

    /** Matches compatible volumes, including the current one while it is available. */
    Predicate<File> volumeFilter();

    /** Returns the pages in reading order without decoding their images. */
    List<PageRef> pages();

    /** Returns the zero-based index of an explicitly opened image, or the first page. */
    default int initialPageIndex() {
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

    default Supplier<Picture> detachedLoad(PageRef page, int maxWidth, int maxHeight) {
        return detachedLoad(page);
    }

    default AnimationClip animation(PageRef page) {
        return null;
    }

    @Override
    default void close() {
    }
}
