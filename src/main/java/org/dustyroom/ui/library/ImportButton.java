package org.dustyroom.ui.library;

import org.dustyroom.ui.i18n.UiText;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;

/** Manual scans stay visible after completion. All reports live until exit. */
final class ImportButton extends JButton {
    private final List<ImportReport> history = new ArrayList<>();
    private final JLabel heading = new JLabel();
    private final JProgressBar bar = new JProgressBar();
    private final JLabel percent = new JLabel();
    private final ImportPopup popup;

    ImportButton(Runnable stop) {
        popup = new ImportPopup(history, stop);
        setLayout(new BorderLayout(8, 0));
        add(heading, BorderLayout.LINE_START);
        bar.setPreferredSize(new Dimension(120, 6));
        add(bar, BorderLayout.CENTER);
        add(percent, BorderLayout.LINE_END);
        setVisible(false);
        UiText.tooltip(this, "import.details");
        UiText.bind(this, "status", ImportButton::refresh);
        addActionListener(_ -> showReport(this));
    }

    ImportReport current() {
        return history.isEmpty() ? null : history.getLast();
    }

    void start(ImportReport report, boolean showProgress) {
        history.add(report);
        setVisible(showProgress);
        refresh();
    }

    void showReport(Component anchor) {
        if (!isVisible()) {
            setVisible(true);
            // Give the newly visible button its bounds before positioning the popup.
            SwingUtilities.invokeLater(() -> openPopup(anchor));
            return;
        }
        openPopup(anchor);
    }

    private void openPopup(Component anchor) {
        if (anchor.isShowing() && current() != null) {
            popup.open(anchor);
        }
    }

    void refresh() {
        ImportReport report = current();
        if (report == null) {
            return;
        }
        boolean counting = report.isCounting() && report.getOutcome() == null;
        bar.setIndeterminate(counting);
        bar.setValue(report.getPercent());
        String value = counting ? "…" : report.getPercent() + "%";
        heading.setText(report.heading());
        percent.setText(value + " ▾");
        String description = report.heading() + " " + value;
        getAccessibleContext().setAccessibleName(description);
        bar.getAccessibleContext().setAccessibleName(description);
        if (popup.isVisible()) {
            popup.refresh();
        }
    }
}
