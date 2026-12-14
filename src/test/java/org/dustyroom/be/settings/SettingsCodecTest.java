package org.dustyroom.be.settings;

import org.dustyroom.support.storage.PreferenceCase;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SettingsCodecTest {
    @Test
    void oldPreferencesKeepTheirThemeAndScale() {
        PreferenceCase example = PreferenceCase.themeAndScale();

        assertEquals(example.getExpected(), SettingsCodec.decode(example.getValues()));
    }
}
