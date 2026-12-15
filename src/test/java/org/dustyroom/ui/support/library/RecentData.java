package org.dustyroom.ui.support.library;

import lombok.Getter;
import org.dustyroom.be.models.state.BookState;

import java.util.List;

@Getter
final class RecentData {
    private BookState single;
    private List<BookState> chapters;
    private String heading;
    private String removeBook;
    private String removeGroup;
    private List<String> bookIds;
    private List<String> groupIds;
}
