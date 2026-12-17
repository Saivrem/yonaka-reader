package org.dustyroom.be.models.state;

import lombok.Value;
import org.dustyroom.be.models.library.ChapterOwner;

import java.util.List;
import java.util.Map;

/** A single ordered history window and its labels, read from the same snapshot. */
@Value
public class RecentHistory {
    List<BookState> books;
    Map<ReadingTarget, ChapterOwner> owners;

    public RecentHistory(List<BookState> books, Map<ReadingTarget, ChapterOwner> owners) {
        this.books = List.copyOf(books);
        this.owners = Map.copyOf(owners);
    }
}
