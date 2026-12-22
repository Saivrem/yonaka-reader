package org.dustyroom.be.library;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.utils.FileUtils;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Evidence of a layout or content change. Never used to establish identity on its own. */
@UtilityClass
public class LibraryStamp {
    /** The fast path must never open a previously validated document. */
    public static boolean isCurrent(Path file, String saved) {
        if (saved == null) {
            return false;
        }
        try {
            BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class, NOFOLLOW_LINKS);
            return attributes.isRegularFile() && saved.startsWith(prefix(attributes));
        } catch (IOException | SecurityException unavailable) {
            return false;
        }
    }

    private static String prefix(BasicFileAttributes attributes) {
        return attributes.size() + ":" + attributes.lastModifiedTime().toMillis() + ":";
    }

    public static boolean sameContent(String saved, String current) {
        if (saved == null || current == null) {
            return false;
        }
        if (saved.equals(current)) {
            return true;
        }
        return contentKey(saved).equals(contentKey(current));
    }

    /** Exclude the fast-path size and modification time when identifying the same content. */
    public static String contentKey(String stamp) {
        return stamp.substring(stamp.lastIndexOf(':') + 1);
    }

    /** Reuse a verified document only while its attributes still match the candidate. */
    public static String resolve(Path path, String candidate) {
        return isCurrent(path, candidate) ? candidate : of(path);
    }

    /** Abort the batch if the chapter disappeared or changed after the scanner verified it. */
    public static String forChapter(LibrarySource source) {
        Path path = LibraryPaths.localPath(source.getPath()).orElse(null);
        String scanned = source.getStamp();
        String current = path == null ? null : resolve(path, scanned);
        if (scanned != null && !sameContent(scanned, current)) {
            throw new IllegalStateException(I18n.text("scan.unreadable"));
        }
        return current;
    }

    public static String of(Path source) {
        try {
            BasicFileAttributes attributes = Files.readAttributes(source, BasicFileAttributes.class, NOFOLLOW_LINKS);
            if (attributes.isRegularFile()) {
                return prefix(attributes) + documentDigest(source);
            }
            if (attributes.isDirectory()) {
                return imageLayout(source);
            }
        } catch (IOException | UncheckedIOException | SecurityException | IllegalArgumentException ignored) {
            // A failed stat cannot justify a cache hit or a destructive change.
        }
        return null;
    }

    private static MessageDigest newDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    /**
     * Verify and fingerprint an archive from a single reading of its index.
     * Use the regular file attributes just checked by the scanner. Return null if there are no pages.
     *
     * @throws IOException if the archive cannot be opened or read
     */
    static String verifyArchive(Path file, BasicFileAttributes attributes, Runnable checkCancelled) throws IOException {
        MessageDigest digest = newDigest();
        if (!updateArchive(digest, file, checkCancelled)) {
            return null;
        }
        return prefix(attributes) + HexFormat.of().formatHex(digest.digest());
    }

    /** ZIP already indexes its entries and their checksums. A PDF needs a streaming digest. */
    private static String documentDigest(Path file) throws IOException {
        MessageDigest digest = newDigest();
        if (FileUtils.isZipFile.test(file.toFile())) {
            updateArchive(digest, file, () -> {});
        } else {
            try (DigestOutputStream output = new DigestOutputStream(OutputStream.nullOutputStream(), digest)) {
                Files.copy(file, output);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static boolean updateArchive(MessageDigest digest, Path file, Runnable checkCancelled) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile());
             Stream<? extends ZipEntry> entries = zip
                     .stream()
                     .peek(_ -> checkCancelled.run())) {
            Iterator<? extends ZipEntry> pages = FileUtils.sortedImages(entries)
                    .iterator();
            if (!pages.hasNext()) {
                return false;
            }
            pages.forEachRemaining(entry -> {
                update(digest, entry.getName(), entry.getSize());
                update(digest, "crc", entry.getCrc());
            });
            return true;
        }
    }

    private static void update(MessageDigest digest, String name, long value) {
        digest.update(name.getBytes(StandardCharsets.UTF_8));
        digest.update((byte) 0);
        digest.update(Long.toString(value).getBytes(StandardCharsets.UTF_8));
        digest.update((byte) 0);
    }

    private static String imageLayout(Path directory) throws IOException {
        List<Path> images;
        try (Stream<Path> files = Files.list(directory)) {
            images = files
                    .filter(file -> FileUtils.isImage.test(file.toFile()))
                    .sorted()
                    .toList();
        }
        MessageDigest digest = newDigest();
        for (Path file : images) {
            update(digest, file.getFileName().toString(), Files.size(file));
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
