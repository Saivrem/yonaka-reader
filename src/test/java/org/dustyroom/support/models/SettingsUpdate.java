package org.dustyroom.support.models;

import lombok.Getter;
import org.dustyroom.be.models.state.FitMode;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.ViewerTheme;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

public final class SettingsUpdate {
    private String name;
    @Getter
    private String directory;
    private ViewerTheme theme;
    private FitMode mode;
    private double zoom;
    private String expected;

    public static SettingsUpdate[] changes() {
        return json("/models/settings-update.json", SettingsUpdate[].class);
    }

    public ReaderSettings applyToDefaults() {
        ReaderSettings settings = ReaderSettings.defaults();
        assertSame(settings, settings.setTheme(theme).setFitMode(mode).setZoom(zoom));
        check(settings);
        return settings;
    }

    public void check(ReaderSettings actual) {
        assertEquals(json("/models/" + expected + ".json", ReaderSettings.class), actual, name);
    }

    @Override
    public String toString() {
        return name;
    }
}
