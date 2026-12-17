package org.dustyroom.ui.loading;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.utils.FileUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps recently read sources in reading order. A merged library work takes
 * precedence over the archive's immediate parent when grouping is enabled.
 */
@UtilityClass
public class RecentGroups {

    private static final int MAX_CARDS = 6;

    public static List<List<BookState>> select(List<BookState> history, boolean grouped, Map<String, ChapterOwner> owners) {
        Map<String, List<BookState>> groups = new LinkedHashMap<>();
        for (BookState book : history) {
            String source = book.getSourceId();
            String key = grouped ? groupKey(source, owners.get(source)) : source;
            if (groups.size() < MAX_CARDS || groups.containsKey(key)) {
                groups.computeIfAbsent(key, _ -> new ArrayList<>()).add(book);
            }
        }
        return groups.values()
                .stream()
                .map(List::copyOf)
                .toList();
    }

    private static String groupKey(String source, ChapterOwner owner) {
        if (owner != null) {
            return "work:" + owner.getId();
        }
        File file = new File(source);
        if (FileUtils.isSupportedArchive(file.getName())) {
            String parent = file.getParent();
            if (parent != null) {
                return "folder:" + parent;
            }
        }
        return "book:" + source;
    }
}
