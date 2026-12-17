package org.dustyroom.ui.loading;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.utils.FileUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Groups the visible history without merging shelf chapters with direct opens of the same file. */
@UtilityClass
public class RecentGroups {
    private static final int MAX_CARDS = 6;

    public static List<List<BookState>> select(List<BookState> history, boolean grouped,
                                               Map<ReadingTarget, ChapterOwner> owners) {
        if (!grouped) {
            return history
                    .stream()
                    .limit(MAX_CARDS)
                    .map(List::of)
                    .toList();
        }

        Map<String, List<BookState>> groups = new LinkedHashMap<>();
        for (BookState book : history) {
            ReadingTarget target = book.getTarget();
            String key = groupKey(target, owners.get(target));
            if (groups.size() < MAX_CARDS || groups.containsKey(key)) {
                groups.computeIfAbsent(key, _ -> new ArrayList<>()).add(book);
            }
        }
        return groups.values()
                .stream()
                .map(List::copyOf)
                .toList();
    }

    private static String groupKey(ReadingTarget target, ChapterOwner owner) {
        if (target.getChapterId() != null) {
            return owner == null ? "chapter:" + target.getChapterId() : "work:" + owner.getId();
        }
        if (target.getOpeningRoot() != null) {
            return "root:" + target.getOpeningRoot();
        }

        File file = new File(target.getSourceId());
        if (FileUtils.isSupportedArchive(file.getName()) && file.getParent() != null) {
            return "folder:" + file.getParent();
        }
        return "book:" + target.getSourceId();
    }
}
