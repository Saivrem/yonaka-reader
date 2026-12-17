package org.dustyroom.be.models.state;

import lombok.Value;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

@Value
public class Bookmark {
    long id;
    String name;
    String workId;
    String workPath;
    String workTitle;
    BookState state;

    /** Shelf entries follow the work across edits and moves. Independent snapshots group by path. */
    public static Collection<List<Bookmark>> byWork(List<Bookmark> entries) {
        return entries
                .stream()
                .collect(Collectors.groupingBy(Bookmark::groupKey, LinkedHashMap::new, Collectors.toList()))
                .values();
    }

    private String groupKey() {
        return workId == null ? workPath : workId;
    }
}
