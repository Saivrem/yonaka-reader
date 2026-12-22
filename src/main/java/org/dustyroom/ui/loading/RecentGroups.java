package org.dustyroom.ui.loading;

import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.StringUtils;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.RecentHistory;
import org.dustyroom.be.models.view.RecentBook;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableSet;
import java.util.TreeSet;

/** Keep all positions of each visible card, separating shelf chapters from direct openings. */
@UtilityClass
class RecentGroups {
    static final int MAX_CARDS = 6;
    private static final int SHORT_ID_LENGTH = 8;

    static List<List<BookState>> select(RecentHistory history, boolean grouped) {
        if (!grouped) {
            return history.getBooks()
                    .stream()
                    .map(List::of)
                    .toList();
        }

        Map<Map.Entry<String, Boolean>, List<BookState>> groups = new LinkedHashMap<>();
        for (BookState book : history.getBooks()) {
            ReadingTarget target = book.getTarget();
            String folder = RecentBook.folderOf(book, history.getOwners().get(target));
            Map.Entry<String, Boolean> key = Map.entry(folder, target.getChapterId() != null);
            if (groups.size() < MAX_CARDS || groups.containsKey(key)) {
                groups.computeIfAbsent(key, _ -> new ArrayList<>()).add(book);
            }
        }
        return groups.values()
                .stream()
                .map(List::copyOf)
                .toList();
    }

    /** Compare chapter names within a card, or across the visible individual entries when grouping is off. */
    static Map<ReadingTarget, ChapterOwner> labels(RecentHistory history, List<List<BookState>> groups, boolean grouped) {
        Map<ReadingTarget, ChapterOwner> labels = new HashMap<>(history.getOwners());
        List<List<BookState>> scopes = grouped ? groups : List.of(history.getBooks());
        for (List<BookState> scope : scopes) {
            Map<String, List<ReadingTarget>> chapters = new HashMap<>();
            for (BookState book : scope) {
                ReadingTarget target = book.getTarget();
                ChapterOwner owner = labels.get(target);
                if (owner != null && owner.getWorkId() != null) {
                    chapters.computeIfAbsent(owner.getChapter(), _ -> new ArrayList<>()).add(target);
                }
            }
            for (List<ReadingTarget> matches : chapters.values()) {
                if (matches.size() > 1) {
                    distinguishWorks(matches, labels, grouped);
                }
            }
        }
        return labels;
    }

    private static void distinguishWorks(List<ReadingTarget> matches, Map<ReadingTarget, ChapterOwner> labels,
                                         boolean grouped) {
        Map<String, NavigableSet<String>> works = new HashMap<>();
        for (ReadingTarget target : matches) {
            ChapterOwner owner = labels.get(target);
            works.computeIfAbsent(owner.getTitle(), _ -> new TreeSet<>()).add(owner.getWorkId());
        }

        for (ReadingTarget target : matches) {
            ChapterOwner owner = labels.get(target);
            String title = owner.getTitle();
            NavigableSet<String> ids = works.get(title);
            if (ids.size() > 1) {
                title += " [" + shortId(owner.getWorkId(), ids) + "]";
            } else if (works.size() == 1) {
                continue;
            }

            if (grouped) {
                String name = owner.getTitle().equals(owner.getChapter()) ? title : title + " — " + owner.getChapter();
                labels.put(target, owner.withChapter(name));
            } else {
                labels.put(target, owner.withTitle(title));
            }
        }
    }

    private static String shortId(String id, NavigableSet<String> ids) {
        // Only the two sorted neighbours can share the longest prefix with this ID.
        int previous = StringUtils.indexOfDifference(id, ids.lower(id));
        int next = StringUtils.indexOfDifference(id, ids.higher(id));
        return StringUtils.left(id, Math.max(SHORT_ID_LENGTH, Math.max(previous, next) + 1));
    }
}
