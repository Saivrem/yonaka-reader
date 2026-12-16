package org.dustyroom.be.models.library;

import lombok.Value;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** Explicit import folders in selection order and paths belonging to removed works. */
@Value
public class LibraryRefresh {
    List<Path> folders;
    Set<String> excludedPaths;

    public LibraryRefresh(List<Path> folders, Set<String> excludedPaths) {
        this.folders = List.copyOf(folders);
        this.excludedPaths = Set.copyOf(excludedPaths);
    }
}
