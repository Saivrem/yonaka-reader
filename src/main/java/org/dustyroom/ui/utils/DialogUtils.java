package org.dustyroom.ui.utils;

import org.dustyroom.be.i18n.I18n;
import lombok.experimental.UtilityClass;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.net.URI;
import java.util.ResourceBundle;

@UtilityClass
public class DialogUtils {
    public static String aboutText() {
        String version = ResourceBundle.getBundle("yonaka").getString("version");
        return I18n.text("about.text", version);
    }

    public static void showAbout(JFrame parent) {
        JOptionPane.showMessageDialog(parent,
                aboutText(),
                I18n.text("ui.about_yonaka_reader"), JOptionPane.INFORMATION_MESSAGE,
                BrandAssets.aboutIcon());
    }

    public static void reportIssue(Component parent) {
        openLink(parent, "ui.report_issue", "https://github.com/Saivrem/yonaka-reader/issues/new");
    }

    public static void translationGuide(Component parent) {
        openLink(parent, "ui.translation_guide", "https://github.com/Saivrem/yonaka-reader/blob/main/docs/translations.md");
    }

    private static void openLink(Component parent, String titleKey, String url) {
        try {
            Desktop.getDesktop().browse(URI.create(url));
        } catch (IOException | UnsupportedOperationException | SecurityException failure) {
            JTextField address = new JTextField(url);
            address.setEditable(false);
            String title = I18n.text(titleKey);
            address.getAccessibleContext().setAccessibleName(title);
            JOptionPane.showMessageDialog(parent, address, title, JOptionPane.INFORMATION_MESSAGE);
        }
    }

    public static void showError(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, I18n.text("ui.error"), JOptionPane.ERROR_MESSAGE);
    }
}
