package org.dustyroom.be.models.library;

import lombok.Value;

import java.util.List;
import java.util.Set;

/**
 * Complete works touched by one committed batch, including the original owners of known chapters.
 * A path is new only when this batch inserted its chapter.
 */
@Value
public class LibraryImportResult {
    List<LibraryWork> works;
    Set<String> addedPaths;

    public LibraryImportResult(List<LibraryWork> works, Set<String> addedPaths) {
        this.works = List.copyOf(works);
        this.addedPaths = Set.copyOf(addedPaths);
    }
}
