package org.dustyroom.ui.support;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.state.ViewerTheme;
import org.dustyroom.ui.utils.UiUtils;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import static org.junit.jupiter.api.Assertions.assertTrue;

public final class SwingDefaults implements AutoCloseable {
    private final LookAndFeel lookAndFeel = UIManager.getLookAndFeel();
    private final Locale locale = JComponent.getDefaultLocale();
    private final ViewerTheme theme = UiUtils.currentTheme();
    private final boolean decoratedFrames = JFrame.isDefaultLookAndFeelDecorated();
    private final boolean decoratedDialogs = JDialog.isDefaultLookAndFeelDecorated();
    private final Map<String, Object> overrides = new HashMap<>();

    public SwingDefaults() {
        for (String key : I18n.english().getMessages().keySet()) {
            if (key.startsWith("swing.")) {
                String property = key.substring("swing.".length());
                // put returns the application override, including null for inherited values.
                Object previous = UIManager.put(property, UIManager.get(property));
                UIManager.put(property, previous);
                overrides.put(property, previous);
            }
        }
    }

    @Override
    public void close() {
        try {
            if (theme != UiUtils.currentTheme()) {
                assertTrue(UiUtils.installTheme(theme), "Restore original Reader theme");
            }
        } finally {
            restoreDefaults();
        }
    }

    private void restoreDefaults() {
        try {
            if (lookAndFeel != UIManager.getLookAndFeel()) {
                UIManager.setLookAndFeel(lookAndFeel);
            }
        } catch (UnsupportedLookAndFeelException failure) {
            throw new AssertionError("Restore original look and feel", failure);
        } finally {
            JComponent.setDefaultLocale(locale);
            JFrame.setDefaultLookAndFeelDecorated(decoratedFrames);
            JDialog.setDefaultLookAndFeelDecorated(decoratedDialogs);
            overrides.forEach(UIManager::put);
        }
    }
}
