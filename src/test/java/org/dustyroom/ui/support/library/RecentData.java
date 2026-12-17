package org.dustyroom.ui.support.library;

import lombok.Getter;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;

import java.util.List;

@Getter
final class RecentData {
    private BookState single;
    private BookState folder;
    private ReadingTarget folderTarget;
    private String fileHeading;
    private List<BookState> chapters;
    private String heading;
    private String removeBook;
    private String removeFile;
    private String removeGroup;
    private List<ReadingTarget> bookTargets;
    private List<ReadingTarget> groupTargets;
}
