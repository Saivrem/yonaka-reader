package org.dustyroom.ui.support.session;

import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.ui.loading.BoundedImageCache;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

public abstract class ImageCacheFixture {
    private final Map<String, BufferedImage> images = new LinkedHashMap<>();
    private CacheCase example;
    private BoundedImageCache cache;

    protected void prepareCache(String name) {
        example = Arrays.stream(json("/session/cache.json", CacheCase[].class))
                        .filter(scenario -> name.equals(scenario.getName()))
                        .findFirst()
                        .orElseThrow();
        cache = new BoundedImageCache(example.getCapacity(), example.getLimit());
        example.getInitial().forEach(this::put);
    }

    protected void put(String name) {
        put(name, name);
    }

    protected void put(String name, String image) {
        Dimension size = example.getImages().get(image);
        BufferedImage value = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB);
        images.put(name, value);
        cache.put(key(name), value);
    }

    protected void read(String name) {
        assertSame(images.get(name), cache.get(key(name)), name);
    }

    protected void expectCache() {
        List<String> retained = images.keySet()
                                      .stream()
                                      .filter(name -> cache.contains(key(name)))
                                      .toList();
        assertEquals(example.getRetained(), retained, "Retained pages");
        assertEquals(example.getRetained().size(), cache.size(), "Entry count");
        assertEquals(example.getBytes(), cache.estimatedBytes(), "Retained bytes");
        retained.forEach(this::read);
    }

    protected void clearCache() {
        cache.clear();
    }

    protected void expectEmptyCache() {
        assertEquals(0, cache.size(), "Entry count");
        assertEquals(0, cache.estimatedBytes(), "Retained bytes");
        images.keySet().forEach(name -> assertNull(cache.get(key(name)), name));
    }

    private PageKey key(String name) {
        if (example.getSharedPageId() != null) {
            return new PageKey(name, example.getSharedPageId());
        }
        return new PageKey("source", name);
    }
}
