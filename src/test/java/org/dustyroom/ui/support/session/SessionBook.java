package org.dustyroom.ui.support.session;

import lombok.Getter;
import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.book.PictureMetadata;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.be.sources.PageSourceException;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** An image source with observable decodes and an optional gate for concurrency tests. */
final class SessionBook implements PageSource {
    @Getter
    private final File volumeRoot;
    @Getter
    private final List<PageRef> pages;
    private final Map<String, BufferedImage> images = new ConcurrentHashMap<>();
    private final Map<String, Integer> loads = new ConcurrentHashMap<>();
    private final AnimationClip animation = new AnimationClip(() -> {
        throw new IOException("Session must not open animation decoders");
    });
    final AtomicInteger closes = new AtomicInteger();
    final AtomicInteger cancelledThumbnails = new AtomicInteger();
    final TaskGate gate = new TaskGate();
    private volatile boolean previews;
    private volatile String broken;
    private volatile String blocked;

    SessionBook(SessionData data, String name) {
        volumeRoot = new File(name);
        pages = data.getBooks().get(name)
                .stream()
                .map(page -> new PageRef(new PageKey(name, page), new PictureMetadata(page, name, volumeRoot)))
                .toList();
        for (PageRef page : pages) {
            String id = page.getKey().pageId();
            Dimension size = data.getPageSizes().getOrDefault(id, data.getPortrait());
            images.put(id, new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB));
        }
    }

    void failOn(int page) {
        broken = key(page).pageId();
    }

    void blockOn(int page) {
        blocked = key(page).pageId();
    }

    PageKey key(int page) {
        return pages.get(page - 1).getKey();
    }

    List<Integer> loadCounts() {
        return pages
                .stream()
                .map(page -> loads.getOrDefault(page.getKey().pageId(), 0))
                .toList();
    }

    @Override
    public PageShape shape(PageRef page) {
        return PageShape.from(images.get(page.getKey().pageId()));
    }

    @Override
    public Picture load(PageRef page) {
        String id = page.getKey().pageId();
        loads.merge(id, 1, Integer::sum);
        if (id.equals(blocked)) {
            blocked = null;
            gate.block();
        }
        if (id.equals(broken)) {
            throw new PageSourceException("Failed to decode " + id, volumeRoot);
        }
        return new Picture(images.get(id), page.getMetadata());
    }

    @Override
    public Supplier<Picture> detachedLoad(PageRef page) {
        return () -> load(page);
    }

    @Override
    public Supplier<Picture> detachedLoad(PageRef page, int maxWidth, int maxHeight, BooleanSupplier cancelled) {
        if (maxWidth == Integer.MAX_VALUE && maxHeight == Integer.MAX_VALUE) {
            return detachedLoad(page);
        }
        return () -> {
            Picture picture = load(page);
            if (cancelled.getAsBoolean()) {
                cancelledThumbnails.incrementAndGet();
                throw new CancellationException();
            }
            return picture;
        };
    }

    void enablePreviews() {
        previews = true;
    }

    @Override
    public Supplier<Picture> detachedPreview(PageRef page, BooleanSupplier cancelled) {
        if (!previews) {
            return null;
        }
        return () -> {
            BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
            image.setRGB(0, 0, pages.indexOf(page) + 1);
            return new Picture(image, page.getMetadata());
        };
    }

    @Override
    public AnimationClip animation(PageRef page) {
        return animation;
    }

    @Override
    public Predicate<File> getVolumeFilter() {
        return volumeRoot::equals;
    }

    @Override
    public void close() {
        closes.incrementAndGet();
    }
}
