package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.ImageCacheFixture;
import org.junit.jupiter.api.Test;

class BoundedImageCacheTest extends ImageCacheFixture {
    @Test
    void evictsLeastRecentlyUsedEntry() {
        prepareCache("two-slots");
        put("first");
        put("second");

        read("first");
        put("third");
        expectCache();
    }

    @Test
    void enforcesEstimatedByteLimit() {
        prepareCache("byte-limit");
        put("first");
        put("second");
        expectCache();
    }

    @Test
    void replacementUpdatesWeightAndClearResetsState() {
        prepareCache("replacement");
        put("page");
        put("page", "larger");
        expectCache();

        clearCache();
        expectEmptyCache();
    }

    @Test
    void doesNotRetainAnImageLargerThanTheWholeBudget() {
        prepareCache("oversized");
        put("oversized");
        expectCache();
    }

    @Test
    void oversizedImageDoesNotEvictExistingEntries() {
        prepareCache("skip-oversized");
        put("retained");
        put("oversized");
        expectCache();
    }
}
