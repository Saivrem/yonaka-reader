package org.dustyroom.support.storage;

import lombok.Getter;
import org.dustyroom.be.models.state.BookState;

import java.util.List;
import java.util.Map;

@Getter
final class NestedShelfData {
    private String book;
    private String moved;
    private Map<String, Map<String, String[]>> contents;
    private List<String> originalOrder;
    private List<String> expandedOrder;
    private List<BookState> positions;
    private BookState shifted;
}
