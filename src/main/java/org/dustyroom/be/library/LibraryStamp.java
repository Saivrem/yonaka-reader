package org.dustyroom.be.library;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.book.SourceAddress;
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
import java.util.List;
import java.util.stream.Stream;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Evidence of a layout or content change. Never used to establish identity on its own. */
@UtilityClass
public class LibraryStamp {
    private static final String ZIP_PAGES = "zip2";
    private static final String ZIP_MIXED = "mixed2";
    private static final String ZIP_CHAPTERS = "chapters2";

    /** Only pre-detector or previously mixed volumes can have legacy image ownership. */
    public static boolean mayOwnImages(String stamp) {
        return stamp != null && !stamp.contains(":" + ZIP_PAGES + ":") && !stamp.contains(":" + ZIP_CHAPTERS + ":");
    }

    /** Old ZIP stamps lack a layout decision. A chapter container needs its full list of entries. */
    static boolean reusable(Path path, String saved) {
        return saved != null && (!FileUtils.isSupportedArchive(path.getFileName().toString())
                || saved.contains(":" + ZIP_PAGES + ":"));
    }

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
        return isCurrent(path, candidate) ? candidate : of(path, candidate);
    }

    /** Abort the batch if the chapter disappeared or changed after the scanner verified it. */
    public static String forChapter(LibrarySource source) {
        Path path = LibraryPaths.localPath(SourceAddress.path(source.getPath())).orElse(null);
        String scanned = source.getStamp();
        String current = path == null ? null : resolve(path, scanned);
        if (scanned != null && !sameContent(scanned, current)) {
            throw new IllegalStateException(I18n.text("scan.unreadable"));
        }
        return current;
    }

    public static String of(Path source) {
        return of(source, null);
    }

    /** Recheck an accepted layout including pre-existing image volumes. */
    public static String of(Path source, String expected) {
        try {
            BasicFileAttributes attributes = Files.readAttributes(source, BasicFileAttributes.class, NOFOLLOW_LINKS);
            if (attributes.isRegularFile()) {
                if (FileUtils.isSupportedArchive(source.getFileName().toString())) {
                    ArchiveIndex index = ArchiveIndex.read(source.toFile(), () -> false);
                    boolean chapters = expected == null ? !index.getChapters().isEmpty()
                            : expected.contains(":" + ZIP_CHAPTERS + ":");
                    return archive(index, attributes, chapters && index.hasArchives());
                }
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

    /** Keep the final digest identical to V2 for image books, even on the first scan with the new detector. */
    static String archive(ArchiveIndex index, BasicFileAttributes attributes, boolean chapters) {
        if (!chapters && !index.hasImages()) {
            return null;
        }
        String layout = ZIP_PAGES;
        if (chapters) {
            layout = ZIP_CHAPTERS;
        } else if (index.hasArchives()) {
            layout = ZIP_MIXED;
        }
        MessageDigest digest = newDigest();
        index.entries(chapters)
                .forEach(entry -> {
                    update(digest, entry.getName(), entry.getSize());
                    update(digest, "crc", entry.getCrc());
                });
        return prefix(attributes) + layout + ":" + HexFormat.of().formatHex(digest.digest());
    }

    private static String documentDigest(Path file) throws IOException {
        MessageDigest digest = newDigest();
        try (DigestOutputStream output = new DigestOutputStream(OutputStream.nullOutputStream(), digest)) {
            Files.copy(file, output);
        }
        return HexFormat.of().formatHex(digest.digest());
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
