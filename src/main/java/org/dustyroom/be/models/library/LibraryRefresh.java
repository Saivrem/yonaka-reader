package org.dustyroom.be.models.library;

import lombok.Value;

import java.nio.file.Path;
import java.util.List;

/** Local folders and unreadable entries in registration order, with source ownership at refresh time. */
@Value
public class LibraryRefresh {
    List<Path> folders;
    List<String> unreadable;
    List<StoredChapter> chapters;

    public LibraryRefresh(List<Path> folders, List<String> unreadable, List<StoredChapter> chapters) {
        this.folders = List.copyOf(folders);
        this.unreadable = List.copyOf(unreadable);
        this.chapters = List.copyOf(chapters);
    }
}
