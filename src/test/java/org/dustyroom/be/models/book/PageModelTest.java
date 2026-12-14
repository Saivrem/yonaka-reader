package org.dustyroom.be.models.book;

import org.dustyroom.support.models.PageExample;
import org.junit.jupiter.api.Test;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageModelTest {
    private final PageExample page = json("/models/page.json", PageExample.class);

    @Test
    void pageKeysKeepValueEqualityAcrossConstructorsAndBuilders() {
        PageKey built = page.buildKey();

        assertEquals(page.getKey(), built);
        page.checkCacheLookup(built);
        assertNotEquals(page.getOther(), built);
    }

    @Test
    void missingSourceIsRejected() {
        assertThrows(NullPointerException.class, page::keyWithoutSource);
    }

    @Test
    void pageReferenceRequiresMetadata() {
        assertThrows(NullPointerException.class, page::referenceWithoutMetadata);
    }

    @Test
    void invalidHeightLeavesPreviousDimensionsIntact() {
        PageShape shape = page.buildPortrait();
        assertEquals(page.getPortrait(), shape);

        assertSame(shape, shape.setWidth(page.getNewWidth()));
        assertTrue(shape.isLandscape());
        assertThrows(IllegalArgumentException.class, () -> shape.setHeight(page.getInvalidHeight()));
        assertEquals(page.getExpected(), shape);
    }

    @Test
    void aPageRequiresBothDimensions() {
        assertThrows(IllegalArgumentException.class, page::shapeWithoutHeight);
    }
}
