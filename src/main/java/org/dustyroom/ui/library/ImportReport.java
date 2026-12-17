package org.dustyroom.ui.library;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.ScanProgress;

import javax.swing.table.AbstractTableModel;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** One import's session-only results. All updates run on the EDT. */
@RequiredArgsConstructor
final class ImportReport extends AbstractTableModel {
    @Getter
    private final Path directory;
    private final List<Map.Entry<String, String>> failures = new ArrayList<>();
    @Getter
    private ScanProgress progress;
    @Getter
    private int added;
    @Getter
    private int known;
    @Getter
    private int skipped;
    @Getter
    private String outcome;
    @Getter
    private String error;

    /** A refresh spans the saved directories instead of one explicitly selected folder. */
    ImportReport() {
        this(null);
    }

    boolean isRefresh() {
        return directory == null;
    }

    void update(List<ScanProgress> events) {
        progress = events.getLast();
        int first = failures.size();
        for (ScanProgress event : events) {
            if (event.getRejection() != null) {
                reject(event.getPath(), event.getRejection());
            }
        }
        notifyRows(first);
    }

    private void reject(String path, String reason) {
        failures.add(Map.entry(path, reason));
        if (!reason.equals("scan.failedFolder")) {
            skipped++;
        }
    }

    void committed(int addedFiles, int knownFiles, Map<ScanProgress, String> excluded) {
        added += addedFiles;
        known += knownFiles;
        int first = failures.size();
        excluded.forEach((event, reason) -> {
            reject(event.getPath(), reason);
            skipped += event.getAcceptedFiles() - 1;
        });
        notifyRows(first);
    }

    private void notifyRows(int first) {
        if (first < failures.size()) {
            fireTableRowsInserted(first, failures.size() - 1);
        }
    }

    void finish(boolean stopped, String failure) {
        error = failure;
        if (error != null) {
            outcome = "import.failed";
        } else if (stopped && (isCounting() || progress.getFolders() < progress.getTotalFolders()
                || added + known + skipped < progress.getTotalFiles())) {
            outcome = "import.stopped";
        } else {
            outcome = "import.complete";
        }
    }

    boolean isCounting() {
        return progress == null || progress.getTotalFiles() < 0;
    }

    int getProcessed() {
        int recorded = added + known + skipped;
        if (outcome == null && !isCounting()) {
            return Math.max(recorded, progress.getFiles());
        }
        return recorded;
    }

    int getPercent() {
        if ("import.complete".equals(outcome)) {
            return 100;
        }
        if (isCounting() || progress.getTotalFiles() == 0) {
            return 0;
        }
        return Math.min(99, (int) (100L * getProcessed() / progress.getTotalFiles()));
    }

    String heading() {
        if (outcome != null) {
            return I18n.text(outcome);
        }
        return I18n.text(isCounting() ? "import.search" : "import.running");
    }

    @Override
    public int getRowCount() {
        return failures.size();
    }

    @Override
    public int getColumnCount() {
        return 2;
    }

    @Override
    public String getColumnName(int column) {
        return I18n.text(column == 0 ? "ui.file" : "import.reason");
    }

    @Override
    public String getValueAt(int row, int column) {
        Map.Entry<String, String> failure = failures.get(row);
        return column == 0 ? failure.getKey() : I18n.text(failure.getValue());
    }
}
