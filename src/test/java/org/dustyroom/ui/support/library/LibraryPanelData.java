package org.dustyroom.ui.support.library;

import lombok.Getter;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.Bookmark;

import static org.dustyroom.support.TestResources.json;

@Getter
public final class LibraryPanelData {
    private String originalCover;
    private String replacementCover;
    private BookState position;
    private Bookmark bookmark;
    private String resetError;

    public static LibraryPanelData load() {
        return json("/ui/library-panel.json", LibraryPanelData.class);
    }
}
