package org.dustyroom.be.library;

import lombok.NonNull;
import lombok.Value;
import org.apache.commons.lang3.Strings;
import org.dustyroom.be.utils.FileUtils;
import org.dustyroom.be.utils.NaturalOrderComparator;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Ordered artwork keywords shared by opening, scanning and cover selection. */
@Value
public class CoverKeywords {
    public static final CoverKeywords DEFAULTS = new CoverKeywords(List.of("cover", "logo", "folder", "обложка"));

    List<String> values;

    public CoverKeywords(@NonNull List<String> values) {
        Set<String> seen = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        List<String> keywords = new ArrayList<>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String keyword = value.strip();
            if (!keyword.isEmpty() && seen.add(keyword)) {
                keywords.add(keyword);
            }
        }
        this.values = List.copyOf(keywords);
    }

    public static CoverKeywords fromText(@NonNull String text) {
        return new CoverKeywords(text.lines().toList());
    }

    public String asText() {
        return String.join("\n", values);
    }

    /** Only the stem of a supported image can identify artwork, even inside an archive. */
    public boolean matches(String entry) {
        return FileUtils.isSupportedImage(entry) && priority(entry) >= 0;
    }

    /** Compare matching images in a single location, ignoring any parent directories. */
    Comparator<String> order() {
        return Comparator.comparingInt(this::priority)
                .thenComparing(CoverKeywords::fileName, NaturalOrderComparator.INSTANCE);
    }

    private int priority(String entry) {
        String name = fileName(entry);
        String stem = name.substring(0, name.lastIndexOf('.'));
        for (int index = 0; index < values.size(); index++) {
            String keyword = values.get(index);
            if (Strings.CI.contains(stem, keyword)) {
                // Each keyword owns two consecutive positions, exact before partial.
                return 2 * index + (stem.equalsIgnoreCase(keyword) ? 0 : 1);
            }
        }
        return -1;
    }

    private static String fileName(String entry) {
        return entry.substring(Math.max(entry.lastIndexOf('/'), entry.lastIndexOf('\\')) + 1);
    }
}
