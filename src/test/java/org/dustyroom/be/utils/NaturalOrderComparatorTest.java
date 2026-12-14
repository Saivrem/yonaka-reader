package org.dustyroom.be.utils;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NaturalOrderComparatorTest {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/files/sorting.csv")
    void sortsInNaturalOrder(String name, String input, String expected) {
        List<String> values = new ArrayList<>(List.of(input.split(" ")));
        values.sort(NaturalOrderComparator.INSTANCE);
        assertEquals(List.of(expected.split(" ")), values, name);
    }

    @ParameterizedTest(name = "{0} before {1}")
    @CsvFileSource(resources = "/files/compare.csv")
    void breaksTiesAndComparesNumericTokens(String first, String second) {
        assertTrue(NaturalOrderComparator.INSTANCE.compare(first, second) < 0);
        assertTrue(NaturalOrderComparator.INSTANCE.compare(second, first) > 0);
    }
}
