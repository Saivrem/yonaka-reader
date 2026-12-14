package org.dustyroom.be.models.state;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReaderSettingsTest {
    @Test
    void settingsRetainValidationAndNormalizationAfterChainedUpdates() {
        ReaderSettings settings = ReaderSettings.defaults();
        assertSame(settings, settings.setTheme(ViewerTheme.LIGHT).setFitMode(FitMode.FIT_WIDTH).setZoom(2));
        assertThrows(IllegalArgumentException.class, () -> settings.setZoom(Double.NaN));
        assertEquals(2, settings.getZoom());
        assertThrows(IllegalArgumentException.class, () -> settings.setTheme(null));
        assertEquals(ViewerTheme.LIGHT, settings.getTheme());
        settings.setLastDirectory(null);
        assertEquals("", settings.getLastDirectory());
        assertThrows(IllegalArgumentException.class, () -> ReaderSettings.builder()
                .theme(ViewerTheme.DARK).fitMode(FitMode.FIT_SCREEN).zoom(0).build());
    }
}
