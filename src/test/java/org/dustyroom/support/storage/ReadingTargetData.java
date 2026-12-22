package org.dustyroom.support.storage;

import lombok.Getter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.BookState;

import java.util.List;
import java.util.Map;

@Getter
final class ReadingTargetData {
    private LibraryImport selection;
    private String[] pages;
    private Map<String, BookState> positions;
    private List<String> recent;
    private LibraryWork edited;
    private String firstPage;
    private String orphan;
    private String unmanaged;
    private String cover;
    private String artworkName;
    private String artworkProfile;
    private String fileTitle;
    private Map<String, String> bookmarkNames;
}
