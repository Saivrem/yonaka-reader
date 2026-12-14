package org.dustyroom.ui;

import org.dustyroom.ui.support.files.PlatformFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;

class PlatformUiTest {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/ui/finder.csv")
    void finderOpenRequestsUseTheEdtAndPreservePaths(String example, String input, String expected) {
        PlatformFiles.checkFinderRequest(input, expected);
    }

    @Test
    void macAssociationsMatchSupportedFormats() throws IOException {
        PlatformFiles.checkMacAssociations();
    }
}
