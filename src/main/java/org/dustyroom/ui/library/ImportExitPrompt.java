package org.dustyroom.ui.library;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.ui.i18n.UiText;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.Component;
import java.awt.Window;

/** The active report can finish while the modal exit question is on screen. */
final class ImportExitPrompt extends JOptionPane {
    private static final int NOTICE_MILLIS = 3000;

    private final ImportReport report;
    private final JLabel message;
    private final JButton quit = UiText.button("import.stopAndQuit");
    private final JButton cancel = UiText.button("ui.cancel");
    private final Timer autoExit = new Timer(NOTICE_MILLIS, _ -> setValue(OK_OPTION));

    ImportExitPrompt(ImportReport report) {
        this.report = report;
        message = UiText.label(report.isRefresh() ? "import.refreshQuitConfirm" : "import.quitConfirm");
        setMessageType(QUESTION_MESSAGE);
        setMessage(new Object[]{message, UiText.label("import.savedChapters")});
        setOptions(new Object[]{quit, cancel});
        setInitialValue(cancel);
        quit.addActionListener(_ -> setValue(OK_OPTION));
        cancel.addActionListener(_ -> setValue(CANCEL_OPTION));
        autoExit.setRepeats(false);
    }

    boolean confirm(Component parent) {
        JDialog dialog = createDialog(parent, null);
        try {
            UiText.bind(dialog, "title", target -> target.setTitle(I18n.text("ui.quit")));
            dialog.getRootPane().setDefaultButton(cancel);
            dialog.setVisible(true);
            return Integer.valueOf(OK_OPTION).equals(getValue());
        } finally {
            autoExit.stop();
            dialog.dispose();
        }
    }

    void finished() {
        UiText.text(quit, "ui.quit");
        boolean complete = "import.complete".equals(report.getOutcome());
        if (complete) {
            setMessageType(INFORMATION_MESSAGE);
            UiText.text(message, completionMessage());
        } else {
            setMessageType(WARNING_MESSAGE);
            UiText.text(message, report.getOutcome());
        }

        Window window = SwingUtilities.getWindowAncestor(this);
        if (window != null) {
            window.pack();
            if (complete && window.isShowing()) {
                autoExit.start();
            }
        }
    }

    private String completionMessage() {
        if (report.getRowCount() > 0) {
            return "import.quitSkipped";
        }
        return report.isRefresh() ? "import.refreshQuitComplete" : "import.quitComplete";
    }
}
