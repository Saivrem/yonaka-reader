package org.dustyroom.be.library;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.utils.OSUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.WRITE;

/** Optional identity beside a document or inside a book folder. A marker is never a prerequisite for reading. */
@UtilityClass
public class BookMarker {
    private static final String NAME = ".yonaka";
    private static final String PREFIX = "yonaka-reader:";
    private static final Pattern CONTENT = Pattern.compile(PREFIX + "([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})\n");

    /** Identifies marker names for the scanner without reading the sidecar. */
    public static boolean isMarker(String name) {
        return NAME.equals(name) || (name.startsWith(".") && name.endsWith(NAME) && name.length() > NAME.length() + 1);
    }

    /** Returns the UUID only for a complete Reader marker at an existing local root. */
    public static String read(Path root) {
        try {
            return readFile(location(root));
        } catch (IOException | SecurityException | UnsupportedOperationException unavailable) {
            return null;
        }
    }

    /** An inaccessible or malformed marker is never evidence of its absence. */
    public static boolean missing(Path root) {
        Path file = location(root);
        return file != null && Files.notExists(file, NOFOLLOW_LINKS);
    }

    /** Reuses an existing marker or creates one exclusively. A conflicting file is left untouched. */
    public static String ensure(Path root) {
        String created = create(root);
        return created == null ? read(root) : created;
    }

    /** Return only an identity issued by this call. Never adopt a marker created by a concurrent replacement. */
    public static String create(Path root) {
        try {
            Path file = location(root);
            if (file == null || !Files.notExists(file, NOFOLLOW_LINKS)) {
                return null;
            }
            String id = UUID.randomUUID().toString();
            Files.writeString(file, content(id), US_ASCII, CREATE_NEW, WRITE, NOFOLLOW_LINKS);
            hide(file);
            return id;
        } catch (IOException | SecurityException | UnsupportedOperationException unavailable) {
            return null;
        }
    }

    /** Gives a confirmed copy a new identity only while its original marker still matches. */
    public static boolean replace(Path root, String expected) {
        try {
            Path file = location(root);
            if (expected == null || !expected.equals(readFile(file))) {
                return false;
            }
            Path staged = Files.createTempFile(file.getParent(), ".yonaka-", ".tmp");
            try {
                Files.writeString(staged, content(UUID.randomUUID().toString()), US_ASCII, WRITE, NOFOLLOW_LINKS);
                hide(staged);
                if (!expected.equals(read(root))) {
                    return false;
                }
                Files.move(staged, file, ATOMIC_MOVE, REPLACE_EXISTING);
                return true;
            } finally {
                Files.deleteIfExists(staged);
            }
        } catch (IOException | SecurityException | UnsupportedOperationException unavailable) {
            return false;
        }
    }

    /** Removes only the expected Reader marker. Disconnected or read-only books can keep their marker. */
    public static void remove(Path root, String expected) {
        try {
            Path file = location(root);
            if (file == null && root != null && root.isAbsolute() && root.equals(root.normalize())
                    && root.getParent() != null && LibraryPaths.isDirectory(root.getParent())
                    && Files.notExists(root, NOFOLLOW_LINKS)) {
                // A document may have been removed while its sidecar was left in an accessible folder.
                file = sidecar(root);
            }
            if (expected != null && expected.equals(readFile(file))) {
                Files.delete(file);
            }
        } catch (IOException | SecurityException | UnsupportedOperationException unavailable) {
            // Removing a library or history entry does not depend on write access to the book.
        }
    }

    private static Path location(Path root) {
        if (root == null || !root.isAbsolute() || !root.equals(root.normalize())) {
            return null;
        }
        if (LibraryPaths.isDirectory(root)) {
            return root.resolve(NAME);
        }
        if (LibraryPaths.isRegularFile(root)) {
            return sidecar(root);
        }
        return null;
    }

    private static Path sidecar(Path root) {
        return root.resolveSibling("." + root.getFileName() + NAME);
    }

    private static String readFile(Path file) throws IOException {
        if (file == null || !Files.isRegularFile(file, NOFOLLOW_LINKS)) {
            return null;
        }
        try (InputStream input = Files.newInputStream(file, NOFOLLOW_LINKS)) {
            // A canonical UUID occupies 36 bytes. Read the LF and one extra byte to reject trailing data.
            byte[] bytes = input.readNBytes(PREFIX.length() + 36 + 2);
            Matcher match = CONTENT.matcher(new String(bytes, US_ASCII));
            return match.matches() ? match.group(1) : null;
        }
    }

    private static String content(String id) {
        return PREFIX + id + "\n";
    }

    private static void hide(Path file) throws IOException {
        if (OSUtils.isWindows(OSUtils.currentName())) {
            Files.setAttribute(file, "dos:hidden", true, NOFOLLOW_LINKS);
        }
    }
}
