package org.dustyroom.ui;

import org.dustyroom.be.utils.Constants;
import org.dustyroom.ui.support.files.PlatformFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlatformUiTest {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/ui/finder.csv")
    void finderOpenRequestsUseTheEdtAndPreservePaths(String example, String input, String expected) {
        PlatformFiles.checkFinderRequest(input, expected);
    }

    @Test
    void macAssociationsMatchSupportedFormats() throws IOException {
        List<String> supported = Arrays.stream(Constants.SUPPORTED_FORMATS)
                .sorted()
                .toList();
        assertEquals(supported, PlatformFiles.macAssociations());
    }
}
