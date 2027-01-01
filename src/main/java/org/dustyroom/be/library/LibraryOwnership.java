package org.dustyroom.be.library;

import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.StoredChapter;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/** Matches scanner results against the paths already used by a profile. Used on the scan thread. */
public final class LibraryOwnership {
    private final Map<String, StoredChapter> chapters = new HashMap<>();
    private final Set<String> roots = new HashSet<>();
    private final Map<String, String> markerRoots = new HashMap<>();
    private final Map<String, Optional<String>> observed = new HashMap<>();
    private final Map<String, String> spellings = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private boolean hasStandaloneBooks;

    public LibraryOwnership(List<StoredChapter> stored) {
        for (StoredChapter chapter : stored) {
            String physical = SourceAddress.path(chapter.getPath());
            chapters.put(physical, chapter);
            roots.add(chapter.getRoot());
            if (chapter.getMarkerId() != null) {
                markerRoots.put(chapter.getMarkerId(), chapter.getRoot());
                hasStandaloneBooks |= chapter.getRoot().equals(physical);
            }
            spellings.put(physical, physical);
            spellings.put(chapter.getRoot(), chapter.getRoot());
        }
    }

    /** Share marker reads within one scan. Reconciliation rechecks the root before writing. */
    private String marker(String root) {
        return observed.computeIfAbsent(root, path -> Optional.ofNullable(BookIdentity.at(path))).orElse(null);
    }

    /** Never trust a previous occupant's cached validation, even if size and date match. */
    String stamp(Path file) {
        StoredChapter chapter = chapters.get(file.toString());
        if (chapter == null || !LibraryStamp.reusable(file, chapter.getStamp())
                || !Objects.equals(chapter.getMarkerId(), marker(chapter.getRoot()))
                || !LibraryStamp.isCurrent(file, chapter.getStamp())) {
            return null;
        }
        Path root = Path.of(chapter.getRoot());
        return root.equals(markedRoot(file, root, false)) ? chapter.getStamp() : null;
    }

    /** Keep an existing folder's image volume even if a newer reader can also see chapter archives in it. */
    boolean keepDocument(Path file, String proposedRoot) {
        String physical = storedPath(file.toString());
        // A known standalone book displaced the folder's volume. Inspect its own chapter addresses.
        if (hasStandaloneBooks && markerRoots.containsKey(marker(physical))) {
            return false;
        }
        StoredChapter previous = chapters.get(physical);
        if (previous == null && !markerRoots.isEmpty() && !proposedRoot.equals(physical)) {
            // A folder moved together with its marker. Preserve the same relative volume.
            Path folder = markedRoot(file, Path.of(proposedRoot), false);
            String original = markerRoots.get(marker(folder.toString()));
            if (original != null && !folder.equals(file)) {
                physical = Path.of(original).resolve(folder.relativize(file)).toString();
                previous = chapters.get(physical);
            }
        }
        return previous != null && previous.getPath().equals(physical) && !previous.getRoot().equals(physical)
                && LibraryStamp.mayOwnImages(previous.getStamp());
    }

    /**
     * Resolve ownership before admitting a chapter, including a path occupied by an earlier book.
     *
     * @return true if the work was already on the shelf, including a possible move or copy
     */
    public boolean match(LibraryImport work) {
        LibrarySource source = work.getSources().getFirst();
        Path path = Path.of(storedPath(SourceAddress.path(source.getPath())));
        if (SourceAddress.entry(source.getPath()) != null) {
            String container = path.toString();
            work.setRoot(container);
            for (LibrarySource chapter : work.getSources()) {
                chapter.setPath(SourceAddress.key(container, SourceAddress.entry(chapter.getPath())));
            }
            return known(container);
        }
        source.setPath(path.toString());
        Path scanned = Path.of(work.getRoot());
        Path book = ownerOf(path, scanned, source.isDirectory());
        if (!book.equals(scanned)) {
            work.setTitle(book.getFileName().toString());
            source.setTitle(path.getFileName().toString());
        }
        String root = storedPath(book.toString());
        if (!root.equals(book.toString())) {
            Path relative = book.relativize(path);
            source.setPath(Path.of(root).resolve(relative).toString());
        }
        work.setRoot(root);
        return known(root);
    }

    private boolean known(String root) {
        return roots.contains(root) || !markerRoots.isEmpty() && markerRoots.containsKey(marker(root));
    }

    /** A known marker nested inside the previous grouping wins over the old path, also during reimport. */
    public Path ownerOf(LibrarySource source, Path proposed) {
        Path path = Path.of(storedPath(SourceAddress.path(source.getPath())));
        if (SourceAddress.entry(source.getPath()) != null) {
            return path;
        }
        return ownerOf(path, proposed, source.isDirectory());
    }

    private Path ownerOf(Path source, Path proposed, boolean directory) {
        StoredChapter chapter = chapters.get(source.toString());
        Path group = chapter == null ? proposed : Path.of(chapter.getRoot());
        return markedRoot(source, group, directory);
    }

    private Path markedRoot(Path source, Path group, boolean directory) {
        if (markerRoots.isEmpty() || source.equals(group)) {
            return group;
        }
        // No individual books on the shelf means no known document sidecar to probe for each archive.
        Path candidate = directory || hasStandaloneBooks ? source : source.getParent();
        while (!candidate.equals(group) && candidate.startsWith(group)) {
            String previous = markerRoots.get(marker(candidate.toString()));
            // Overlapping roots can give one directory two roles. Its existing book may own
            // nested archives while the parent work owns the images in this directory.
            boolean sharedFolder = candidate.equals(source) && source.toString().equals(previous);
            if (previous != null && !sharedFolder) {
                return candidate;
            }
            candidate = candidate.getParent();
        }
        return group;
    }

    private String storedPath(String scanned) {
        String candidate = spellings.get(scanned);
        if (candidate == null || candidate.equals(scanned)) {
            return scanned;
        }

        // Older profiles may have stored a user-entered spelling. Only the filesystem
        // can tell whether a different spelling names this same item on the current volume.
        Optional<Path> local = LibraryPaths.localPath(candidate);
        if (local.isPresent()) {
            try {
                if (LibraryPaths.realPath(local.get()).toString().equals(scanned)) {
                    return candidate;
                }
            } catch (IOException ignored) {
                // The stored path is no longer accessible. Keep the verified scan result.
            }
        }
        return scanned;
    }
}
