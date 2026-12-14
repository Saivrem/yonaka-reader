package org.dustyroom.be.models.library;

import org.dustyroom.support.models.LibraryExamples;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;

class LibraryModelTest extends LibraryExamples {
    @Test
    void collectionBuildersAndSettersDoNotRetainCallerOwnedLists() {
        LibraryImport selection = buildSelection();
        checkDetachedSources("expected-import", selection);

        replaceSources(selection);
        checkDetachedSources("expected-replaced", selection);
    }

    @Test
    void workPreservesResumeAndCompletionSemanticsWithMutableDtos() {
        LibraryWork work = buildWork();
        checkWork(work);

        assertThrows(IllegalArgumentException.class, () -> work.setChapters(List.of()));
        checkWork(work);
    }
}
