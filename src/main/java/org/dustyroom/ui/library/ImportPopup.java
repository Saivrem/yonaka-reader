package org.dustyroom.ui.library;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.ScanProgress;
import org.dustyroom.ui.i18n.UiText;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableColumn;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.List;

final class ImportPopup extends JPopupMenu {
    private final List<ImportReport> history;
    private final JLabel heading = new JLabel();
    private final JLabel root = new JLabel();
    private final JLabel counts = new JLabel();
    private final JLabel path = new JLabel();
    private final JLabel results = new JLabel();
    private final JTable failures = new JTable();
    private final JButton previous = UiText.button("ui.previous");
    private final JButton next = UiText.button("ui.next");
    private final JButton stop = UiText.button("import.stop");
    private int index;
    private int measuredRows;

    ImportPopup(List<ImportReport> history, Runnable requestStop) {
        this.history = history;
        JPanel report = new JPanel(new BorderLayout(8, 10));
        report.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        JPanel summary = new JPanel(new GridLayout(0, 1, 0, 5));
        for (JLabel label : List.of(heading, root, counts, path, results)) {
            label.putClientProperty("html.disable", true);
            summary.add(label);
        }
        report.add(summary, BorderLayout.NORTH);
        failures.setFillsViewportHeight(true);
        failures.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        DefaultTableCellRenderer text = new DefaultTableCellRenderer();
        text.putClientProperty("html.disable", true);
        failures.setDefaultRenderer(Object.class, text);
        UiText.accessible(failures, "import.skips");
        JScrollPane scroll = new JScrollPane(failures);
        scroll.setPreferredSize(new Dimension(495, 168));
        report.add(scroll, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 0));
        previous.addActionListener(_ -> select(index - 1));
        next.addActionListener(_ -> select(index + 1));
        stop.addActionListener(_ -> {
            stop.setEnabled(false);
            requestStop.run();
        });
        JButton close = UiText.button("ui.close");
        close.addActionListener(_ -> setVisible(false));
        buttons.add(previous);
        buttons.add(next);
        buttons.add(stop);
        buttons.add(close);
        report.add(buttons, BorderLayout.SOUTH);
        add(report);
        UiText.bind(this, "columns", ImportPopup::translate);
    }

    void open(Component anchor) {
        SwingUtilities.updateComponentTreeUI(this);
        select(history.size() - 1);
        Dimension size = getPreferredSize();
        int width = Math.min(535, anchor.getGraphicsConfiguration().getBounds().width);
        setPopupSize(width, size.height);
        show(anchor, anchor.getWidth() - width, anchor.getHeight());
    }

    private void select(int selected) {
        index = selected;
        failures.setModel(history.get(index));
        previous.setVisible(history.size() > 1);
        next.setVisible(history.size() > 1);
        previous.setEnabled(index > 0);
        next.setEnabled(index < history.size() - 1);
        stop.setEnabled(true);
        translate();
    }

    private void translate() {
        if (failures.getModel() instanceof ImportReport report) {
            for (int i = 0; i < report.getColumnCount(); i++) {
                TableColumn column = failures.getColumnModel().getColumn(i);
                column.setHeaderValue(report.getColumnName(i));
                column.setPreferredWidth(i == 0 ? 255 : 225);
            }
            measuredRows = 0;
            failures.getTableHeader().repaint();
            failures.repaint();
            refresh();
        }
    }

    void refresh() {
        ImportReport report = history.get(index);
        ScanProgress progress = report.getProgress();
        heading.setText(report.heading());
        String scope = report.isRefresh() ? I18n.text("import.allFolders") : report.getDirectory().toString();
        root.setText(scope);
        root.setToolTipText(scope);
        if (report.isCounting()) {
            counts.setText(I18n.text("import.found", progress == null ? 0 : progress.getFolders(),
                    progress == null ? 0 : progress.getFiles()));
        } else {
            counts.setText(I18n.text("import.counts", progress.getFolders(), progress.getTotalFolders(),
                    report.getProcessed(), progress.getTotalFiles()));
        }
        results.setText(I18n.text("import.results", report.getAdded(), report.getKnown(), report.getSkipped()));
        String detail = "";
        if (report.getError() != null) {
            detail = report.getError();
        } else if (report.getOutcome() == null && progress != null) {
            detail = I18n.text("import.current", progress.getPath());
        } else if ("import.stopped".equals(report.getOutcome()) && !report.isCounting()) {
            detail = I18n.text("import.remaining", progress.getTotalFiles() - report.getProcessed());
        } else if ("import.complete".equals(report.getOutcome())) {
            boolean noFolders = report.isRefresh() && progress.getTotalFolders() == 0;
            detail = I18n.text(noFolders ? "import.noFolders" : "import.retained");
        }
        path.setText(detail);
        path.setToolTipText(detail);
        stop.setVisible(report.getOutcome() == null);
        while (measuredRows < report.getRowCount()) {
            for (int column = 0; column < report.getColumnCount(); column++) {
                int width = failures.getFontMetrics(failures.getFont()).stringWidth(report.getValueAt(measuredRows, column)) + 20;
                TableColumn target = failures.getColumnModel().getColumn(column);
                target.setPreferredWidth(Math.max(target.getPreferredWidth(), width));
            }
            measuredRows++;
        }
    }
}
