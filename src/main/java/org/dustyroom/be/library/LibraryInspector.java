package org.dustyroom.be.library;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;

/**
 * Filesystem checks belong on a worker, never in a DTO or on the Swing EDT.
 */
@UtilityClass
public class LibraryInspector {
    public static LibrarySnapshot inspect(List<LibraryWork> works) {
        Set<String> available = new HashSet<>();
        for (LibraryWork work : works) {
            for (LibraryChapter chapter : work.getChapters()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new CancellationException();
                }
                if (isAvailable(chapter.getSource())) {
                    available.add(chapter.getId());
                }
            }
        }
        return new LibrarySnapshot(works, available);
    }

    /**
     * Locate the selected chapter on the worker before opening it or navigating to a neighbor.
     *
     * @throws IllegalStateException if the chapter no longer exists or cannot be read
     */
    public static int availableChapterIndex(List<LibraryChapter> chapters, String path) {
        for (int index = 0; index < chapters.size(); index++) {
            LibrarySource chapter = chapters.get(index).getSource();
            if (path.equals(chapter.getPath()) && LibraryInspector.isAvailable(chapter)) {
                return index;
            }
        }
        throw new IllegalStateException(I18n.text("errors.current_volume_no_longer_exists"));
    }

    /** Resolves a candidate only after checking its stored type and all path components. */
    public static File availableFile(LibrarySource source) {
        return isAvailable(source) ? new File(source.getPath()) : null;
    }

    /** Check just one chapter on the worker without reopening an archive or inspecting the shelf. */
    public static boolean isAvailable(LibrarySource source) {
        Optional<Path> local = LibraryPaths.localPath(source.getPath());
        if (local.isEmpty()) {
            return false;
        }
        Path path = local.get();
        boolean correctType = source.isDirectory() ? LibraryPaths.isDirectory(path) : LibraryPaths.isRegularFile(path);
        return correctType && Files.isReadable(path);
    }
}
