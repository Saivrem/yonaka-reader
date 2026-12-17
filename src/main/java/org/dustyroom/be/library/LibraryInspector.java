package org.dustyroom.be.library;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.ReadingTarget;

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
            if (!matches(work.getRoot(), work.getMarkerId())) {
                continue;
            }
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
    public static int availableChapterIndex(List<LibraryChapter> chapters, ReadingTarget current) {
        for (int index = 0; index < chapters.size(); index++) {
            LibraryChapter chapter = chapters.get(index);
            if (current.equals(chapter.getTarget()) && isAvailable(chapter.getSource())) {
                return index;
            }
        }
        throw new IllegalStateException(I18n.text("errors.current_volume_no_longer_exists"));
    }

    /** Do not offer the former owner's progress after a different book occupies the same path. */
    public static boolean matches(String root, String marker) {
        return marker == null || LibraryPaths.localPath(root).map(BookMarker::read).filter(marker::equals).isPresent();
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
