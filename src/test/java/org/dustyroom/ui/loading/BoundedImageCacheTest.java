package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.ImageCacheFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

class BoundedImageCacheTest extends ImageCacheFixture {
    @Test
    void evictsLeastRecentlyUsedEntry() {
        prepareCache("two-slots");

        read("first");
        put("third");
        expectCache();
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/session/cache-insertions.csv")
    void retainsExpectedPagesAndByteCountAfterInsertion(String name, String scenario, String page) {
        prepareCache(scenario);

        put(page);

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
}
