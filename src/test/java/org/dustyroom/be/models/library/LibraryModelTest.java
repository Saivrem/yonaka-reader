package org.dustyroom.be.models.library;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LibraryModelTest {
    private final LibraryWork example = json("/models/library.json", LibraryWork.class);
    private final LibrarySource source = json("/models/source.json", LibrarySource.class);

    @Test
    void collectionBuildersAndSettersDoNotRetainCallerOwnedLists() {
        List<LibrarySource> caller = new ArrayList<>(List.of(source));
        LibraryImport selection = LibraryImport.builder().root(example.getRoot()).title(example.getTitle())
                .sources(caller).build();
        caller.clear();
        assertEquals(List.of(source), selection.getSources());

        caller.add(source);
        assertSame(selection, selection.setSources(caller));
        caller.clear();
        assertEquals(List.of(source), selection.getSources());
        assertThrows(UnsupportedOperationException.class, selection.getSources()::clear);
    }

    @Test
    void workPreservesResumeAndCompletionSemanticsWithMutableDtos() {
        LibraryWork work = LibraryWork.builder().id(example.getId()).title(example.getTitle())
                .root(example.getRoot()).chapters(example.getChapters()).build();

        assertEquals(example.getChapters().getLast(), work.getResumeChapter());
        assertEquals(1, work.getCompleted());
        assertThrows(IllegalArgumentException.class, () -> work.setChapters(List.of()));
        assertEquals(example.getChapters(), work.getChapters());
    }
}
