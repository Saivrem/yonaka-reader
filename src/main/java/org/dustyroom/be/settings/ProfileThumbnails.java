package org.dustyroom.be.settings;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.LibraryPaths;
import org.dustyroom.be.persistence.ThumbnailFiles;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Moves only Reader thumbnails. Keep the original files until the profile selector commits. */
@UtilityClass
class ProfileThumbnails {
    static void validateMove(Path source, Path target) throws IOException {
        Path from = ThumbnailFiles.directory(source);
        if (!Files.notExists(from, NOFOLLOW_LINKS)) {
            LibraryPaths.realDirectory(from);
        }

        LibraryPaths.realDirectory(target.getParent());
        Path directory = ThumbnailFiles.directory(target);
        if (Files.notExists(directory, NOFOLLOW_LINKS)) {
            return;
        }

        // A fresh profile must not adopt another profile's files as orphans.
        try (DirectoryStream<Path> files = thumbnails(directory)) {
            if (files.iterator().hasNext()) {
                throw new IOException(I18n.text("profile.unfinished"));
            }
        } catch (DirectoryIteratorException failure) {
            throw failure.getCause();
        }
    }

    static void copy(Path source, Path target, Path staging) throws IOException {
        Path from = ThumbnailFiles.directory(source);
        if (Files.notExists(from, NOFOLLOW_LINKS)) {
            return;
        }

        Path to = ThumbnailFiles.directory(target);
        if (Files.notExists(to, NOFOLLOW_LINKS)) {
            Files.createDirectory(to);
        }
        LibraryPaths.realDirectory(to);
        try (DirectoryStream<Path> files = thumbnails(from)) {
            for (Path image : files) {
                try (InputStream input = Files.newInputStream(image, NOFOLLOW_LINKS)) {
                    Files.copy(input, staging);
                }
                Files.move(staging, to.resolve(image.getFileName()));
            }
        } catch (DirectoryIteratorException failure) {
            throw failure.getCause();
        }
    }

    /** After a commit or rollback, discard only copies still identical to the active profile. */
    static void discardCopies(Path inactive, Path active) throws IOException {
        Path from = ThumbnailFiles.directory(inactive);
        Path to = ThumbnailFiles.directory(active);
        if (Files.notExists(from, NOFOLLOW_LINKS) || Files.notExists(to, NOFOLLOW_LINKS)) {
            return;
        }
        LibraryPaths.realDirectory(to);
        try (DirectoryStream<Path> files = thumbnails(from)) {
            if (Files.isSameFile(from, to)) {
                throw new IOException(I18n.text("profile.targetChanged"));
            }
            for (Path file : files) {
                Path original = to.resolve(file.getFileName());
                if (ThumbnailFiles.isThumbnail(original) && Files.mismatch(file, original) == -1) {
                    Files.delete(file);
                }
            }
        } catch (DirectoryIteratorException failure) {
            throw failure.getCause();
        }
        try {
            Files.delete(from);
        } catch (DirectoryNotEmptyException ignored) {
            // Other files and symbolic links stay with their owner.
        }
    }

    private static DirectoryStream<Path> thumbnails(Path directory) throws IOException {
        return Files.newDirectoryStream(LibraryPaths.realDirectory(directory), ThumbnailFiles::isThumbnail);
    }
}
