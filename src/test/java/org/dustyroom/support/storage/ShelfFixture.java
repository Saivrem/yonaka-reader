package org.dustyroom.support.storage;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.library.LibraryStore;
import org.dustyroom.be.models.library.LibraryChapter;

@UtilityClass
public class ShelfFixture {
    /** Select the chapter from the shelf exactly as a library card does. */
    public static LibraryChapter shelfChapter(LibraryStore store, String path) {
        return store.libraryWorks()
                .stream()
                .flatMap(work -> work.getChapters().stream())
                .filter(chapter -> path.equals(chapter.getSource().getPath()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing chapter " + path));
    }
}
