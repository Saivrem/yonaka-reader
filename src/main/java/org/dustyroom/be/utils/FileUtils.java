package org.dustyroom.be.utils;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.models.book.BookFormat;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.dustyroom.be.utils.Constants.*;

@UtilityClass
public class FileUtils {

    public static final Predicate<File> isImage = file -> file != null &&
            isSupportedImage(file.getName()) &&
            !Files.isSymbolicLink(file.toPath()) &&
            file.isFile();
    public static final Predicate<File> containsImages = directory -> {
        File[] children = directory == null ? null : directory.listFiles();
        return children != null && Arrays.stream(children)
                .anyMatch(isImage);
    };
    public static final Predicate<File> isZipFile = file -> file != null &&
            file.isFile() &&
            isSupportedArchive(file.getName());
    public static final Predicate<File> isPdf = file -> file != null &&
            file.isFile() &&
            isSupportedPdf(file.getName());

    public static boolean isSupportedPdf(String path) {
        return bookFormat(path) == BookFormat.PDF;
    }

    public static boolean isSupportedImage(String path) {
        return bookFormat(path) == BookFormat.IMAGE;
    }

    public static boolean isImageEntry(ZipEntry entry) {
        return !entry.isDirectory() && isSupportedImage(entry.getName());
    }

    /**
     * Reading and validation use the same page order, independent of the ZIP central directory.
     */
    public static Stream<? extends ZipEntry> sortedImages(ZipFile archive) {
        return sortedImages(archive.stream());
    }

    public static Stream<? extends ZipEntry> sortedImages(Stream<? extends ZipEntry> entries) {
        return entries
                .filter(FileUtils::isImageEntry)
                .sorted(Comparator.comparing(ZipEntry::getName, NaturalOrderComparator.INSTANCE));
    }

    public static boolean isSupportedArchive(String path) {
        return bookFormat(path) == BookFormat.ARCHIVE;
    }

    /** Compare the filesystem's identity, when available, and observable changes at the same path. */
    public static boolean sameVersion(BasicFileAttributes before, BasicFileAttributes after) {
        return Objects.equals(before.fileKey(), after.fileKey())
                && before.size() == after.size()
                && before.lastModifiedTime().equals(after.lastModifiedTime());
    }

    /**
     * Use the file name on disk, or the entire ZIP entry name to exclude metadata directories.
     */
    public static BookFormat bookFormat(String name) {
        if (!isBookEntry(name)) {
            return BookFormat.UNKNOWN;
        }

        String extension = extensionOf(name).orElse("");
        if (IMAGE_FORMATS.contains(extension)) {
            return BookFormat.IMAGE;
        }
        if (ARCHIVE_FORMATS.contains(extension)) {
            return BookFormat.ARCHIVE;
        }
        return PDF_EXTENSION.equals(extension) ? BookFormat.PDF : BookFormat.UNKNOWN;
    }

    public static Optional<String> extensionOf(String path) {
        if (path == null || path.isBlank()) {
            return Optional.empty();
        }
        int separatorIndex = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        int extensionIndex = path.lastIndexOf('.');
        if (extensionIndex <= separatorIndex + 1 || extensionIndex == path.length() - 1) {
            return Optional.empty();
        }
        return Optional.of(path.substring(extensionIndex + 1).toLowerCase(Locale.ROOT));
    }

    public static boolean isBookEntry(String path) {
        if (path == null || path.startsWith("._") || path.contains("/._") || path.contains("\\._")) {
            return false;
        }
        return FILTERED_PATH_PARTS
                .stream()
                .noneMatch(path::contains);
    }

    /**
     * Compare chapter titles without the document extension so 5.zip precedes 5.5.zip.
     * Keep directory names intact and break ties such as 5.cbz and 5.zip by full title.
     */
    public static <T> Comparator<T> chapterOrder(Function<T, String> title, Predicate<T> document) {
        Function<T, String> sortTitle = chapter -> {
            String name = title.apply(chapter);
            int dot = name.lastIndexOf('.');
            return dot > 0 && document.test(chapter) ? name.substring(0, dot) : name;
        };
        return Comparator.comparing(sortTitle, NaturalOrderComparator.INSTANCE)
                .thenComparing(title, NaturalOrderComparator.INSTANCE);
    }

    /**
     * Prefer the exact entry. Only the filesystem can confirm a different spelling of the same name.
     */
    public static int indexOfFile(List<File> entries, File selected) {
        int exact = entries.indexOf(selected);
        if (exact >= 0 || Files.isSymbolicLink(selected.toPath())) {
            return exact;
        }
        for (int index = 0; index < entries.size(); index++) {
            File entry = entries.get(index);
            if (entry.getPath().equalsIgnoreCase(selected.getPath())) {
                try {
                    if (!Files.isSymbolicLink(entry.toPath()) && Files.isSameFile(selected.toPath(), entry.toPath())) {
                        return index;
                    }
                } catch (IOException | SecurityException unavailable) {
                    // The entry may have disappeared since the directory was listed.
                }
            }
        }
        return -1;
    }

    public static Stream<File> children(File folder) {
        File[] files = folder == null ? null : folder.listFiles();
        return files == null ? Stream.empty() : Arrays.stream(files);
    }

    public static List<File> getSortedFiles(File file, Predicate<File> predicate) {
        return children(file)
                .filter(predicate)
                .sorted(Comparator.comparing(File::getName, NaturalOrderComparator.INSTANCE))
                .toList();
    }

    public static File normalize(File file) {
        return file == null ? null : file.toPath().toAbsolutePath().normalize().toFile();
    }

    public static String normalizedPath(File file) {
        return file == null ? "" : normalize(file).getPath();
    }

    public static File resolve(String saved, String home) {
        if (saved != null && !saved.isBlank()) {
            try {
                Path path = Path.of(saved);
                if (path.isAbsolute() && Files.isDirectory(path) && Files.isReadable(path)) {
                    return path.toFile();
                }
            } catch (InvalidPathException | SecurityException ignored) { /* fall back to home */ }
        }
        return new File(home);
    }
}
