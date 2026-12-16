package org.dustyroom.be.models.library;

import lombok.Value;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Local folders and unreadable entries in registration order, with source ownership at refresh time. */
@Value
public class LibraryRefresh {
    List<Path> folders;
    List<String> unreadable;
    Set<String> removedRoots;
    Map<String, String> owners;

    public LibraryRefresh(List<Path> folders, List<String> unreadable, Set<String> removedRoots,
                          Map<String, String> owners) {
        this.folders = List.copyOf(folders);
        this.unreadable = List.copyOf(unreadable);
        this.removedRoots = Set.copyOf(removedRoots);
        this.owners = Map.copyOf(owners);
    }
}
