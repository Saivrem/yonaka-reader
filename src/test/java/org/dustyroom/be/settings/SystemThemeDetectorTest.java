package org.dustyroom.be.settings;

import org.dustyroom.support.storage.WindowsThemeCase;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SystemThemeDetectorTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("org.dustyroom.support.storage.WindowsThemeCase#registryResponses")
    void parsesWindowsAppearanceWithoutGuessingOnFailure(WindowsThemeCase example) {
        assertEquals(example.expectedTheme(), SystemThemeDetector.parseWindows(example.getOutput()));
    }
}
