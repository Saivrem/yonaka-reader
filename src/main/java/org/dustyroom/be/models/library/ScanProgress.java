package org.dustyroom.be.models.library;

import lombok.Value;

/**
 * One scan event. Paths are relative to the selected root and totals are -1 during discovery.
 * During verification, files and folders count completed items. Each accepted source is emitted
 * once, with its number of files. A rejected file or folder carries a translation key.
 */
@Value
public class ScanProgress {
    String path;
    int folders;
    int totalFolders;
    int files;
    int totalFiles;
    LibraryImport accepted;
    int acceptedFiles;
    String rejection;
}
