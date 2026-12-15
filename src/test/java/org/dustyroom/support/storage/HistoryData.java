package org.dustyroom.support.storage;

import lombok.Getter;
import org.dustyroom.be.models.state.BookState;

import java.util.List;

@Getter
final class HistoryData {
    private List<BookState> initial;
    private int limit;
    private int fullLimit;
    private List<BookState> expected;
    private BookState update;
    private List<BookState> afterUpdate;
}
