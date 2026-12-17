package org.dustyroom.be.library;

import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import java.util.TreeMap;

/** Matches scanner results against the paths already used by a profile. Used on the scan thread. */
public final class LibraryOwnership {
    private final Map<String, String> owners;
    private final Set<String> roots;
    private final Map<String, String> spellings = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    public LibraryOwnership(Map<String, String> owners) {
        this.owners = Map.copyOf(owners);
        roots = new HashSet<>(owners.values());
        owners.forEach((source, root) -> {
            spellings.put(source, source);
            spellings.put(root, root);
        });
    }

    /** Returns the owning shelf root, or null for a new chapter. Leaves the scan's spelling intact. */
    public String ownerOf(String source) {
        return owners.get(storedPath(source));
    }

    /**
     * Preserves the actual owner of a known chapter even when an overlapping folder
     * suggests a different grouping. A new chapter follows the scanner's grouping.
     *
     * @return true on the first encounter of a work absent from the original shelf
     */
    public boolean match(LibraryImport work) {
        LibrarySource source = work.getSources().getFirst();
        String path = source.getPath();
        String owner = owners.get(path);
        if (owner == null) {
            path = storedPath(path);
            source.setPath(path);
            owner = owners.get(path);
        }
        String scanned = work.getRoot();
        String root = owner == null ? storedPath(scanned) : owner;
        if (owner == null && !root.equals(scanned)) {
            // New chapters must use the same verified spelling as the older volume.
            Path relative = Path.of(scanned).relativize(Path.of(path));
            source.setPath(Path.of(root).resolve(relative).toString());
        }
        work.setRoot(root);
        return roots.add(work.getRoot());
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
