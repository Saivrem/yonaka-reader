package org.dustyroom.ui.loading;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.RecentHistory;
import org.dustyroom.be.models.view.RecentBook;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Limit the number of folders while keeping every position in each visible folder. */
@UtilityClass
class RecentGroups {
    static final int MAX_CARDS = 6;

    static List<List<BookState>> select(RecentHistory history, boolean grouped) {
        if (!grouped) {
            return history.getBooks()
                    .stream()
                    .map(List::of)
                    .toList();
        }

        Map<String, List<BookState>> groups = new LinkedHashMap<>();
        for (BookState book : history.getBooks()) {
            String key = RecentBook.folderOf(book, history.getOwners().get(book.getTarget()));
            if (groups.size() < MAX_CARDS || groups.containsKey(key)) {
                groups.computeIfAbsent(key, _ -> new ArrayList<>()).add(book);
            }
        }
        return groups.values()
                .stream()
                .map(List::copyOf)
                .toList();
    }
}
