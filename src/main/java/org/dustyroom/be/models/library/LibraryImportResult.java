package org.dustyroom.be.models.library;

import lombok.Value;

import java.util.List;
import java.util.Set;

/**
 * Complete works touched by one committed batch, including the original owners of known chapters.
 * A path is new only when the batch inserted its chapter, even if it also restored a hidden work.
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
