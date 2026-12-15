package org.dustyroom.ui.support;

import org.dustyroom.be.models.state.ViewerTheme;
import org.dustyroom.ui.utils.UiUtils;

import java.awt.Color;
import java.util.Arrays;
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

public abstract class ThemeFixture extends SwingFixture {
    private final ThemeSample[] themes = json("/ui/themes.json", ThemeSample[].class);

    private JPanel panel;
    private LookAndFeel original;

    protected void openInDarkTheme() {
        Edt.run(() -> {
            assertTrue(UiUtils.installTheme(ViewerTheme.DARK));
            panel = new JPanel();
            assertTheme(panel, themes[0]);
        });
    }

    protected void switchTheme(ViewerTheme mode) {
        Edt.run(() -> {
            assertTrue(UiUtils.installTheme(mode));
            SwingUtilities.updateComponentTreeUI(panel);
            ThemeSample expected = Arrays.stream(themes)
                    .filter(sample -> sample.getMode() == mode)
                    .findFirst()
                    .orElseThrow();
            assertTheme(panel, expected);
        });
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

    protected void customizeSwingDefaults() {
        original = Edt.call(this::installCustomDefaults);
    }

    protected void failAfterSwitchingTheme() {
        assertThrows(IllegalStateException.class, () -> Edt.run(this::abortThemeChange));
    }

    protected void checkRestoredDefaults() {
        Edt.run(this::checkCustomDefaults);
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

    private void checkCustomDefaults() {
        assertSame(original, UIManager.getLookAndFeel());
        assertEquals(ViewerTheme.DARK, UiUtils.currentTheme());
        assertEquals(Locale.FRENCH, JComponent.getDefaultLocale());
        assertTrue(JFrame.isDefaultLookAndFeelDecorated());
        assertTrue(JDialog.isDefaultLookAndFeelDecorated());
        assertEquals("Custom", UIManager.getString("OptionPane.yesButtonText"));
        assertNull(UIManager.put("OptionPane.noButtonText", null), "No application override");
    }
}
