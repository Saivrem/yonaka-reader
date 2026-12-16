package org.dustyroom.ui.support.library;

import lombok.Value;

import java.util.List;

/** Report values visible after the worker has finished, with portable fixture paths. */
@Value
public class BackgroundImportReport {
    String directory;
    String outcome;
    String error;
    int percent;
    int added;
    int known;
    int skipped;
    int processed;
    Integer folders;
    Integer totalFolders;
    Integer totalFiles;
    List<List<String>> rejections;

    public BackgroundImportReport(String directory, String outcome, String error, int percent, int added, int known,
                                  int skipped, int processed, Integer folders, Integer totalFolders, Integer totalFiles,
                                  List<List<String>> rejections) {
        this.directory = directory;
        this.outcome = outcome;
        this.error = error;
        this.percent = percent;
        this.added = added;
        this.known = known;
        this.skipped = skipped;
        this.processed = processed;
        this.folders = folders;
        this.totalFolders = totalFolders;
        this.totalFiles = totalFiles;
        this.rejections = rejections
                .stream()
                .map(List::copyOf)
                .toList();
    }
}
