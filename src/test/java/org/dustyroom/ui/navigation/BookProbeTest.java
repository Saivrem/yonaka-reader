package org.dustyroom.ui.navigation;

import org.dustyroom.ui.support.files.BookProbeFixture;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;

class BookProbeTest extends BookProbeFixture {
    @ParameterizedTest(name = "Volume replaced by a link: {0}")
    @ValueSource(strings = {"cover", "image-covers"})
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void onlyAnExplicitSelectionMayFollowTheLinkedVolume(String example) throws IOException {
        selectVolume(example);

        redirectVolume();

        expectAccess(false);
    }
}
