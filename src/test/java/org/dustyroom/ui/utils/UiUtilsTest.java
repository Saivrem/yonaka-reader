package org.dustyroom.ui.utils;

import org.dustyroom.be.models.state.ViewerTheme;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.SwingDefaults;
import org.dustyroom.ui.support.SwingFixture;
import org.dustyroom.ui.support.ThemeSample;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.util.Locale;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiUtilsTest extends SwingFixture {
    private final ThemeSample[] themes = json("/ui/themes.json", ThemeSample[].class);

    @Test
    void switchesBothThemesAndUpdatesExistingComponents() {
        Edt.run(() -> {
            assertTrue(UiUtils.installTheme(ViewerTheme.DARK));
            JPanel panel = new JPanel();
            assertTheme(panel, themes[0]);
            switchTheme(panel, themes[1]);
            switchTheme(panel, themes[0]);
        });
    }

    private void switchTheme(JPanel panel, ThemeSample expected) {
        assertTrue(UiUtils.installTheme(expected.getMode()));
        SwingUtilities.updateComponentTreeUI(panel);
        assertTheme(panel, expected);
    }

    private void assertTheme(JPanel panel, ThemeSample expected) {
        assertEquals(expected.getMode(), UiUtils.currentTheme());
        assertEquals(expected.getName(), UIManager.getLookAndFeel().getName());
        Color color = Color.decode(expected.getBackground());
        assertEquals(color, panel.getBackground());
        assertEquals(color, UIManager.getColor("Viewer.background"));
        assertFalse(JFrame.isDefaultLookAndFeelDecorated());
        assertFalse(JDialog.isDefaultLookAndFeelDecorated());
    }

    @Test
    void failedThemeSetupRestoresSwingDefaults() {
        Edt.run(() -> {
            LookAndFeel original = installCustomDefaults();
            assertThrows(IllegalStateException.class, this::abortThemeChange);
            checkCustomDefaults(original);
        });
    }

    private LookAndFeel installCustomDefaults() {
        assertTrue(UiUtils.installTheme(ViewerTheme.DARK));
        JComponent.setDefaultLocale(Locale.FRENCH);
        JFrame.setDefaultLookAndFeelDecorated(true);
        JDialog.setDefaultLookAndFeelDecorated(true);
        UIManager.put("OptionPane.yesButtonText", "Custom");
        UIManager.put("OptionPane.noButtonText", null);
        return UIManager.getLookAndFeel();
    }

    private void abortThemeChange() {
        try (SwingDefaults ignored = new SwingDefaults()) {
            assertTrue(UiUtils.installTheme(ViewerTheme.LIGHT));
            throw new IllegalStateException("Abort after changing Swing defaults");
        }
    }

    private void checkCustomDefaults(LookAndFeel original) {
        assertSame(original, UIManager.getLookAndFeel());
        assertEquals(ViewerTheme.DARK, UiUtils.currentTheme());
        assertEquals(Locale.FRENCH, JComponent.getDefaultLocale());
        assertTrue(JFrame.isDefaultLookAndFeelDecorated());
        assertTrue(JDialog.isDefaultLookAndFeelDecorated());
        assertEquals("Custom", UIManager.getString("OptionPane.yesButtonText"));
        assertNull(UIManager.put("OptionPane.noButtonText", null), "No application override");
    }
}
