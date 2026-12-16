package org.dustyroom.support.storage;

import lombok.Getter;
import org.dustyroom.be.models.library.LibraryImport;

import java.util.List;

@Getter
final class LibraryRefreshData {
    private String visible;
    private String sibling;
    private LibraryImport series;
    private LibraryImport images;
    private String renamedTitle;
    private List<String> recoveredFolders;
    private LibraryImport removed;
    private List<String> selections;
    private List<String> folders;
    private List<String> excludedPaths;
}
