package org.dustyroom.ui.support.library;

import lombok.Getter;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryWork;

import java.awt.Dimension;
import java.util.List;
import java.util.stream.IntStream;

@Getter
public final class ShelfData {
    private Dimension viewport;
    private int count;
    private int earlierTitles;
    private List<Integer> initial;
    private List<Integer> bottom;

    public List<LibraryWork> works() {
        return worksFrom(0);
    }

    public List<LibraryWork> worksWithEarlierTitles() {
        return worksFrom(-earlierTitles);
    }

    private List<LibraryWork> worksFrom(int first) {
        return IntStream.range(first, count)
                .mapToObj(Integer::toString)
                .map(id -> new LibraryWork(id, id, id, 0, List.of(LibraryChapter.builder().id(id).build())))
                .toList();
    }
}
