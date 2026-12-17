package org.dustyroom.be.models.state;

import org.dustyroom.support.models.SettingsUpdate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReaderSettingsTest {
    @ParameterizedTest(name = "Reject invalid update for {0}")
    @MethodSource("org.dustyroom.support.models.SettingsUpdate#changes")
    void invalidUpdatesPreservePreviousSettings(SettingsUpdate change) {
        ReaderSettings settings = change.applyToDefaults();

        assertThrows(IllegalArgumentException.class, () -> settings.setZoom(Double.NaN));
        change.check(settings);
        assertThrows(IllegalArgumentException.class, () -> settings.setTheme(null));
        change.check(settings);
    }

    @ParameterizedTest(name = "Clear last directory for {0}")
    @MethodSource("org.dustyroom.support.models.SettingsUpdate#changes")
    void clearingLastDirectoryPreservesOtherSettings(SettingsUpdate change) {
        ReaderSettings settings = change.applyToDefaults();
        settings.setLastDirectory(change.getDirectory());
        assertEquals(change.getDirectory(), settings.getLastDirectory());

        settings.setLastDirectory(null);
        change.check(settings);
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/models/rejected-zoom.csv")
    void rejectsInvalidInitialZoom(String name, double zoom) {
        ReaderSettings settings = ReaderSettings.defaults();

        assertThrows(IllegalArgumentException.class,
                () -> new ReaderSettings(settings.getTheme(), settings.getFitMode(), zoom));
    }
}
