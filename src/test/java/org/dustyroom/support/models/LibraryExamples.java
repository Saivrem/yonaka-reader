package org.dustyroom.support.models;

import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;

import java.util.ArrayList;
import java.util.List;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public abstract class LibraryExamples {
    private final LibraryWork input = json("/models/library.json", LibraryWork.class);
    private final List<LibrarySource> caller = new ArrayList<>();

    protected LibraryImport buildSelection() {
        caller.add(json("/models/source.json", LibrarySource.class));
        return new LibraryImport(input.getRoot(), input.getTitle(), caller);
    }

    protected void replaceSources(LibraryImport selection) {
        caller.add(json("/models/replacement.json", LibrarySource.class));
        selection.setSources(caller);
    }

    protected void checkDetachedSources(String expected, LibraryImport selection) {
        caller.clear();
        assertEquals(json("/models/" + expected + ".json", LibraryImport.class), selection);
        assertThrows(UnsupportedOperationException.class, selection.getSources()::clear, expected);
    }

    protected LibraryWork buildWork() {
        return new LibraryWork(input.getId(), input.getTitle(), input.getRoot(),
                input.getAddedAt(), input.getChapters());
    }

    protected void checkWork(LibraryWork work) {
        LibraryWork expected = json("/models/expected-work.json", LibraryWork.class);
        assertEquals(expected, work);
        assertEquals(expected.getChapters().getLast(), work.getResumeChapter());
        assertEquals(1, work.getCompleted());
    }
}
