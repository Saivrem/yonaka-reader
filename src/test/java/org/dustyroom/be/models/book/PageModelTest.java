package org.dustyroom.be.models.book;

import org.dustyroom.support.models.PageExample;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageModelTest {
    @Test
    void invalidHeightLeavesPreviousDimensionsIntact() {
        PageExample page = json("/models/page.json", PageExample.class);
        PageShape shape = page.getPortrait();
        assertFalse(shape.isLandscape());

        shape.setWidth(page.getNewWidth());
        assertTrue(shape.isLandscape());
        assertThrows(IllegalArgumentException.class, () -> shape.setHeight(page.getInvalidHeight()));
        assertEquals(page.getExpected(), shape);
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/models/rejected-dimensions.csv")
    void rejectsNonPositiveDimensions(String name, int width, int height) {
        assertThrows(IllegalArgumentException.class, () -> new PageShape(width, height));
    }
}
