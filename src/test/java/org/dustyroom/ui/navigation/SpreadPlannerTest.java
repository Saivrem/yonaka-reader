package org.dustyroom.ui.navigation;

import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.book.PictureMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.fail;

class SpreadPlannerTest {
    private final SpreadPlanner planner = new SpreadPlanner();
    private final List<PageRef> pages = List.of(page("1"), page("2"), page("3"));

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/unpaired.csv")
    void skipsShapeLookupForUnpairedPages(String name, int start, boolean twoPages, boolean shifted) {
        assertNull(planner.secondPage(pages, start, twoPages, shifted, _ -> fail(name)));
    }

    @Test
    void skipsNextShapeAfterLandscape() {
        assertNull(planner.secondPage(pages, 0, true, false, this::landscape));
    }

    @Test
    void alignsShiftedPortraitPair() {
        assertEquals(1, planner.anchor(pages, 2, true, true, _ -> new PageShape(1, 2)));
    }

    private PageShape landscape(PageRef page) {
        assertSame(pages.getFirst(), page);
        return new PageShape(2, 1);
    }

    private static PageRef page(String name) {
        return new PageRef(new PageKey("book", name), new PictureMetadata(name, "book", null));
    }
}
