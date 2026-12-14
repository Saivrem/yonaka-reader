package org.dustyroom.be.models.book;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageModelTest {
    private final PageKey key = json("/models/page.json", PageKey.class);

    @Test
    void pageKeysKeepValueEqualityAcrossConstructorsAndBuilders() {
        PageKey equal = PageKey.builder().sourceId(key.sourceId()).pageId(key.pageId()).build();

        Map<PageKey, String> cache = new HashMap<>();
        cache.put(key, "cached page");
        assertEquals(key, equal);
        assertEquals("cached page", cache.get(equal));
        assertNotEquals(new PageKey("other", key.pageId()), key);
    }

    @Test
    void missingSourceIsRejected() {
        assertThrows(NullPointerException.class, () -> PageKey.builder().pageId(key.pageId()).build());
    }

    @Test
    void pageReferenceRequiresMetadata() {
        assertThrows(NullPointerException.class, () -> PageRef.builder().key(key).build());
    }

    @Test
    void invalidHeightLeavesPreviousDimensionsIntact() {
        PageShape shape = PageShape.builder().width(100).height(200).build();
        assertSame(shape, shape.setWidth(300));
        assertTrue(shape.isLandscape());
        assertThrows(IllegalArgumentException.class, () -> shape.setHeight(0));
        assertEquals(new PageShape(300, 200), shape);
    }

    @Test
    void aPageRequiresBothDimensions() {
        assertThrows(IllegalArgumentException.class, () -> PageShape.builder().width(10).build());
    }
}
