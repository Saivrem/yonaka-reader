package org.dustyroom.be.settings;

import org.dustyroom.support.storage.PreferenceCase;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SettingsCodecTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("org.dustyroom.support.storage.PreferenceCase#profiles")
    void followsTheSystemUnlessTheProfileChoseAFixedTheme(PreferenceCase example) {
        assertEquals(example.getExpected(), SettingsCodec.decode(example.getValues()));
    }
}
