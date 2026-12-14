package org.dustyroom.be.utils;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OSUtilsTest {
    @ParameterizedTest(name = "[{index}] {0}")
    @CsvFileSource(resources = "/files/mac.csv")
    void recognizesMacSystemNames(String name, boolean expected) {
        assertEquals(expected, OSUtils.isMac(name));
    }
}
