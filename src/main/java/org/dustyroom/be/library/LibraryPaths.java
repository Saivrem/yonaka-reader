package org.dustyroom.be.library;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Optional;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

@UtilityClass
public class LibraryPaths {
    /** Parses a stored absolute path without touching the filesystem or resolving it against the working directory. */
    public static Optional<Path> localPath(String value) {
        // Unix would silently reinterpret a Windows network share as a local directory.
        if (value == null || (File.separatorChar == '/' && value.startsWith("//"))) {
            return Optional.empty();
        }
        try {
            Path path = Path.of(value);
            return path.isAbsolute() && path.equals(path.normalize()) ? Optional.of(path) : Optional.empty();
        } catch (InvalidPathException exception) {
            return Optional.empty();
        }
    }

    /**
     * Uses the filesystem's own spelling for an existing directory after checking its ancestors.
     *
     * @throws IOException if any component is inaccessible, a symbolic link or not a directory
     */
    public static Path realDirectory(Path directory) throws IOException {
        try {
            Path actual = realPath(directory);
            if (!Files.isDirectory(actual, NOFOLLOW_LINKS)) {
                throw new NotDirectoryException(directory.toString());
            }
            return actual;
        } catch (IOException exception) {
            throw new IOException(I18n.text("errors.select_a_real_folder_not_a_symbolic_link"), exception);
        }
    }

    /**
     * Returns the filesystem spelling of a stored file or directory.
     *
     * @throws IOException if the path is inaccessible or contains a symbolic link
     */
    public static Path realPath(Path path) throws IOException {
        Path absolute = path.toAbsolutePath().normalize();
        checkComponents(absolute);
        Path actual = absolute.toRealPath();
        if (!actual.equals(absolute)) {
            checkComponents(absolute);
        }
        return actual;
    }

    private static void checkComponents(Path absolute) throws IOException {
        Path parent = absolute.getParent();
        if ((parent != null && !isDirectory(parent))
                || Files.readAttributes(absolute, BasicFileAttributes.class, NOFOLLOW_LINKS).isSymbolicLink()) {
            throw new IOException(I18n.text("errors.select_a_real_folder_not_a_symbolic_link"));
        }
    }

    static boolean isRegularFile(Path path) {
        Path parent = path.getParent();
        return parent != null && isDirectory(parent) && Files.isRegularFile(path, NOFOLLOW_LINKS);
    }

    // NOFOLLOW_LINKS only protects the last component of each lookup.
    static boolean isDirectory(Path absolute) {
        Path current = absolute.getRoot();
        if (absolute.getNameCount() == 0) {
            return Files.isDirectory(current, NOFOLLOW_LINKS);
        }
        for (Path part : absolute) {
            current = current.resolve(part);
            if (!Files.isDirectory(current, NOFOLLOW_LINKS)) {
                return false;
            }
        }
        return true;
    }
}
