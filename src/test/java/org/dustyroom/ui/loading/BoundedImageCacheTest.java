package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.ImageCacheFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BoundedImageCacheTest extends ImageCacheFixture {
    @Test
    void evictsLeastRecentlyUsedEntry() {
        prepareCache("two-slots");

        read("first");
        put("third");
        expectCache();
    }

    @Test
    void enforcesEstimatedByteLimit() {
        prepareCache("byte-limit");
        put("second");
        expectCache();
    }

    @Test
    void replacementUpdatesWeightAndClearResetsState() {
        prepareCache("replacement");
        put("page", "larger");
        expectCache();

        clearCache();
        expectEmptyCache();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"oversized", "skip-oversized"})
    void rejectsOversizedImagesWithoutChangingTheCache(String scenario) {
        prepareCache(scenario);
        put("oversized");
        expectCache();
    }

    @Test
    void keepsSameNamedPagesFromDifferentBooksSeparate() {
        prepareCache("same-page");
        put("second-book");
        expectCache();
    }
}
