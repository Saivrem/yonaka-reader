package org.dustyroom.be.utils;

import org.dustyroom.support.files.SortCase;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NaturalOrderComparatorTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("org.dustyroom.support.files.SortCase#examples")
    void sortsInNaturalOrder(SortCase example) {
        List<String> names = example.getInput();
        names.sort(NaturalOrderComparator.INSTANCE);

        assertEquals(example.getExpected(), names, example.getName());
    }

    @ParameterizedTest(name = "{0} before {1}")
    @CsvFileSource(resources = "/files/compare.csv")
    void breaksTiesAndComparesNumericTokens(String first, String second) {
        assertTrue(NaturalOrderComparator.INSTANCE.compare(first, second) < 0);
        assertTrue(NaturalOrderComparator.INSTANCE.compare(second, first) > 0);
    }
}
