package org.dustyroom.be.library;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.ReadingTarget;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;

/**
 * Filesystem checks belong on a worker, never in a DTO or on the Swing EDT.
 */
@UtilityClass
public class LibraryInspector {
    public static LibrarySnapshot inspect(List<LibraryWork> works) {
        Set<String> available = new HashSet<>();
        Map<String, Boolean> containers = new HashMap<>();
        for (LibraryWork work : works) {
            if (Thread.currentThread().isInterrupted()) {
                throw new CancellationException();
            }
            if (!BookIdentity.readable(work)) {
                continue;
            }
            for (LibraryChapter chapter : work.getChapters()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new CancellationException();
                }
                LibrarySource source = chapter.getSource();
                // All chapters in an archive share a single filesystem lookup for this snapshot.
                boolean readable = SourceAddress.entry(source.getPath()) == null
                        ? isAvailable(source)
                        : containers.computeIfAbsent(SourceAddress.path(source.getPath()), _ -> isAvailable(source));
                if (readable) {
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

    /** Resolves a candidate only after checking its stored type and all path components. */
    public static File availableFile(LibrarySource source) {
        Path path = availablePath(source);
        return path == null ? null : path.toFile();
    }

    /** Start at the book root or a standalone document's parent. Null leaves the chooser at its default. */
    public static File coverDirectory(LibraryWork work) {
        Path directory = LibraryPaths.localPath(work.getRoot()).orElse(null);
        if (directory == null) {
            return null;
        }

        LibrarySource source = work.getChapters().getFirst().getSource();
        if (!source.isDirectory() && work.getRoot().equals(SourceAddress.path(source.getPath()))) {
            directory = directory.getParent();
        }

        BasicFileAttributes attributes = LibraryPaths.bookAttributes(directory);
        if (attributes == null || !attributes.isDirectory() || !Files.isReadable(directory)) {
            return null;
        }
        return directory.toFile();
    }

    /** Check just one chapter on the worker without reopening an archive or inspecting the shelf. */
    public static boolean isAvailable(LibrarySource source) {
        return availablePath(source) != null;
    }

    static Path availablePath(LibrarySource source) {
        Path path = LibraryPaths.localPath(SourceAddress.path(source.getPath())).orElse(null);
        return availableAttributes(path, source) == null ? null : path;
    }

    static BasicFileAttributes availableAttributes(Path path, LibrarySource source) {
        BasicFileAttributes attributes = LibraryPaths.bookAttributes(path);
        if (attributes == null || attributes.isDirectory() != source.isDirectory()) {
            return null;
        }
        return Files.isReadable(path) ? attributes : null;
    }
}
