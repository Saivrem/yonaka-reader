package org.dustyroom.ui.support.session;

import org.dustyroom.be.iterators.ImageIterator;
import org.dustyroom.be.iterators.ImageIteratorException;
import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.book.PictureMetadata;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** An image source with observable decodes and an optional gate for concurrency tests. */
final class SessionBook implements ImageIterator {
    private final File root;
    private final List<PageRef> pages;
    private final Map<String, BufferedImage> images = new ConcurrentHashMap<>();
    private final Map<String, Integer> loads = new ConcurrentHashMap<>();
    private final AnimationClip animation = new AnimationClip(() -> {
        throw new IOException("Session must not open animation decoders");
    });
    final AtomicInteger closes = new AtomicInteger();
    final TaskGate gate = new TaskGate();
    private String broken;
    private volatile String blocked;

    SessionBook(SessionData data, String name) {
        root = new File(name);
        pages = data.getBooks().get(name)
                    .stream()
                    .map(page -> new PageRef(new PageKey(name, page), new PictureMetadata(page, name, root)))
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
    public Picture load(PageRef page) {
        String id = page.getKey().pageId();
        loads.merge(id, 1, Integer::sum);
        if (id.equals(blocked)) {
            blocked = null;
            gate.block();
        }
        if (id.equals(broken)) {
            throw new ImageIteratorException("Failed to decode " + id, root);
        }
        return new Picture(images.get(id), page.getMetadata());
    }

    @Override
    public Supplier<Picture> detachedLoad(PageRef page) {
        return () -> load(page);
    }

    @Override
    public AnimationClip animation(PageRef page) {
        return animation;
    }

    @Override
    public File getVolumeRoot() {
        return root;
    }

    @Override
    public List<PageRef> pages() {
        return pages;
    }

    @Override
    public int initialPageIndex() {
        return 0;
    }

    @Override
    public void close() {
        closes.incrementAndGet();
    }

    @Override
    public void init() {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setFile(File file) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Picture next() {
        throw new UnsupportedOperationException();
    }

    @Override
    public Picture prev() {
        throw new UnsupportedOperationException();
    }

    @Override
    public Picture first() {
        throw new UnsupportedOperationException();
    }

    @Override
    public Picture last() {
        throw new UnsupportedOperationException();
    }

    @Override
    public Picture nextVol() {
        throw new UnsupportedOperationException();
    }

    @Override
    public Picture prevVol() {
        throw new UnsupportedOperationException();
    }

    @Override
    public PageRef switchToNextVolume() {
        throw new UnsupportedOperationException();
    }

    @Override
    public PageRef switchToPreviousVolume() {
        throw new UnsupportedOperationException();
    }
}
