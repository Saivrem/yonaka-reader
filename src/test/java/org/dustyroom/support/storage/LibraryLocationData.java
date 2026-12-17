package org.dustyroom.support.storage;

import lombok.Getter;
import org.dustyroom.be.models.state.BookState;

@Getter
final class LibraryLocationData {
    private String folder;
    private String archive;
    private String sidecar;
    private String destination;
    private String firstPage;
    private String renamed;
    private String bookmark;
    private String title;
    private String description;
    private String folderMarker;
    private String replacementMarker;
    private BookState position;
}
