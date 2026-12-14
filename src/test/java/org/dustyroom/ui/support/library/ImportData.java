package org.dustyroom.ui.support.library;

import lombok.Getter;
import org.dustyroom.be.models.library.LibraryImport;

import java.util.List;

@Getter
public final class ImportData {
    private List<LibraryImport> works;
    private String edit;
    private List<LibraryImport> initial;
    private List<LibraryImport> archiveOnly;
    private List<LibraryImport> bothChapters;
}
