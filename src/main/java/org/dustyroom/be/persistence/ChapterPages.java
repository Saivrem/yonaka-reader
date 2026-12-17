package org.dustyroom.be.persistence;

import lombok.Getter;
import org.dustyroom.be.models.book.PageRef;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One-based lookup for reimport. Repeated ZIP names resolve to the first page but still count towards the total. */
final class ChapterPages {
    @Getter
    private final int count;
    private final Map<String, Integer> numbers;

    ChapterPages(List<PageRef> pages) {
        count = pages.size();
        numbers = HashMap.newHashMap(count);
        for (int index = 0; index < count; index++) {
            numbers.putIfAbsent(pages.get(index).getKey().pageId(), index + 1);
        }
    }

    int numberOf(String key) {
        return numbers.getOrDefault(key, 0);
    }
}
