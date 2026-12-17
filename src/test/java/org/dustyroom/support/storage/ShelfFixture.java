package org.dustyroom.support.storage;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.library.LibraryStore;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryMatch;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@UtilityClass
public class ShelfFixture {
    /** Accept scanned input through the same identity check as the import worker. */
    public static void importScanned(LibraryStore store, LibraryImport selection) {
        assertEquals(LibraryMatch.IMPORT, store.matchLibrary(selection), selection.getRoot());
        store.importWorks(List.of(selection));
    }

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
