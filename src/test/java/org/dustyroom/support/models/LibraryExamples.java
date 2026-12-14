package org.dustyroom.support.models;

import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;

import java.util.ArrayList;
import java.util.List;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

public abstract class LibraryExamples {
    private final LibraryWork input = json("/models/library.json", LibraryWork.class);
    private final List<LibrarySource> caller = new ArrayList<>();

    protected LibraryImport buildSelection() {
        caller.add(json("/models/source.json", LibrarySource.class));
        return LibraryImport.builder()
                .root(input.getRoot())
                .title(input.getTitle())
                .sources(caller)
                .build();
    }

    protected void replaceSources(LibraryImport selection) {
        caller.add(json("/models/replacement.json", LibrarySource.class));
        assertSame(selection, selection.setSources(caller));
    }

    protected void checkDetachedSources(String expected, LibraryImport selection) {
        caller.clear();
        assertEquals(json("/models/" + expected + ".json", LibraryImport.class), selection);
        assertThrows(UnsupportedOperationException.class, selection.getSources()::clear);
    }

    protected LibraryWork buildWork() {
        return LibraryWork.builder()
                .id(input.getId())
                .title(input.getTitle())
                .root(input.getRoot())
                .chapters(input.getChapters())
                .build();
    }

    protected void checkWork(LibraryWork work) {
        LibraryWork expected = json("/models/expected-work.json", LibraryWork.class);
        assertEquals(expected, work);
        assertEquals(expected.getChapters().getLast(), work.getResumeChapter());
        assertEquals(1, work.getCompleted());
    }
}
