package org.dustyroom.support.models;

import lombok.Getter;
import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertSame;

@Getter
public final class PageExample {
    private PageKey key;
    private PageKey other;
    private PageShape portrait;
    private int newWidth;
    private int invalidHeight;
    private PageShape expected;

    public PageKey buildKey() {
        return PageKey.builder().sourceId(key.sourceId()).pageId(key.pageId()).build();
    }

    public void checkCacheLookup(PageKey lookup) {
        Map<PageKey, PageShape> cache = new HashMap<>();
        cache.put(key, portrait);
        assertSame(portrait, cache.get(lookup), "Equivalent keys must find the cached page");
    }

    public PageKey keyWithoutSource() {
        return PageKey.builder().pageId(key.pageId()).build();
    }

    public PageRef referenceWithoutMetadata() {
        return PageRef.builder().key(key).build();
    }

    public PageShape buildPortrait() {
        return PageShape.builder().width(portrait.getWidth()).height(portrait.getHeight()).build();
    }

    public PageShape shapeWithoutHeight() {
        return PageShape.builder().width(portrait.getWidth()).build();
    }
}
