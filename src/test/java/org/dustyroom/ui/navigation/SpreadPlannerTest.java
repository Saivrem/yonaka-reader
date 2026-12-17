package org.dustyroom.ui.navigation;

import org.dustyroom.support.books.PlannerFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SpreadPlannerTest extends PlannerFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/unpaired.csv")
    void unpairedPagesOnlyReadNecessaryShapes(String name, int start, boolean twoPages, boolean shifted) {
        assertNull(planner.secondPage(pages, start, twoPages, shifted, this::shape));
        expectLookups(name);
    }

    @Test
    void alignsShiftedPortraitPair() {
        assertEquals(pairAnchor(), planner.anchor(pages, selectedPortrait(), true, true, this::shape));
        expectLookups("shifted pair");
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/previous-anchor.csv")
    void reconstructsOnlyTheNecessaryPartOfThePreviousSpread(String name, int current, int expected) {
        assertEquals(expected, planner.previousAnchor(pages, current, this::shape));
        expectLookups(name);
    }
}
