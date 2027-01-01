package org.dustyroom.support.storage;

import lombok.Getter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.state.BookState;

import java.util.List;
import java.util.Map;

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
    private Map<String, String> owners;
    private Map<String, String> additionalOwners;
    private List<String> windowsWorks;
    private List<String> windowsParents;
    private List<String> unixWorks;
    private List<String> unixParents;
    private String malformed;
    private String readable;
    private String nestedEntry;
    private BookState legacyPage;
    private String originalPage;
    private String replacementPage;
}
