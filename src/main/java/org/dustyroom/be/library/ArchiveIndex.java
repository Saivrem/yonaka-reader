package org.dustyroom.be.library;

import lombok.Getter;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.book.BookFormat;
import org.dustyroom.be.utils.FileUtils;
import org.dustyroom.be.utils.NaturalOrderComparator;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/** A single reading of the outer ZIP directory. Entry names remain exact keys, never filesystem paths. */
public final class ArchiveIndex {
    private static final int MAX_ENTRIES = 1_000_000;
    private static final int MAX_KEY_CHARS = 64 * 1024 * 1024;
    private static final Comparator<String> CHAPTER_ORDER = FileUtils.chapterOrder(Function.identity(), _ -> true);

    @Getter
    private final List<String> chapters;
    private final List<ZipEntry> images;
    private final List<ZipEntry> archives;

    /**
     * Recognize chapter archives in the root or a single wrapper without extracting them.
     * Only a ZIP without chapter archives is read as an image book.
     *
     * @throws IOException if the ZIP is unreadable or the chapter layout is ambiguous
     * @throws CancellationException if the scan is cancelled or interrupted
     */
    public static ArchiveIndex read(File file, BooleanSupplier cancelled) throws IOException {
        checkCancelled(cancelled);
        List<ZipEntry> images = new ArrayList<>();
        List<ZipEntry> archives = new ArrayList<>();
        try (ZipFile archive = new ZipFile(file)) {
            if (archive.size() > MAX_ENTRIES) {
                throw new ZipException(I18n.text("scan.invalidArchive"));
            }
            int remaining = MAX_KEY_CHARS;
            Enumeration<? extends ZipEntry> entries = archive.entries();
            while (entries.hasMoreElements()) {
                checkCancelled(cancelled);
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName();
                BookFormat format = FileUtils.bookFormat(name);
                remaining -= name.length();
                if (format == BookFormat.ARCHIVE) {
                    remaining -= file.getPath().length();
                }
                if (remaining < 0) {
                    throw new ZipException(I18n.text("scan.invalidArchive"));
                }
                if (format == BookFormat.IMAGE) {
                    images.add(entry);
                } else if (format == BookFormat.ARCHIVE) {
                    archives.add(entry);
                }
            }
        }
        checkCancelled(cancelled);
        return new ArchiveIndex(images, archives);
    }

    private static void checkCancelled(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) {
            throw new CancellationException();
        }
    }

    private ArchiveIndex(List<ZipEntry> images, List<ZipEntry> archives) throws ArchiveLayoutException {
        this.images = images;
        this.archives = archives;
        if (BookLayout.of(hasImages(), hasArchives()) != BookLayout.VOLUMES) {
            chapters = List.of();
            return;
        }

        String wrapper = parent(archives.getFirst().getName());
        Set<String> names = new HashSet<>();
        for (ZipEntry chapter : archives) {
            String name = chapter.getName();
            if (!parent(name).equals(wrapper) || !names.add(name)) {
                throw new ArchiveLayoutException();
            }
        }
        chapters = names
                .stream()
                .sorted(CHAPTER_ORDER)
                .toList();
    }

    private static String parent(String name) throws ArchiveLayoutException {
        int slash = name.indexOf('/');
        if (name.contains("\\") || slash == 0 || slash != name.lastIndexOf('/')
                || name.startsWith("./") || name.startsWith("../")) {
            throw new ArchiveLayoutException();
        }
        return name.substring(0, slash + 1);
    }

    boolean hasImages() {
        // Empty entries still participate in V2 fingerprints, but cannot establish a readable image volume.
        return images
                .stream()
                .anyMatch(image -> image.getSize() > 0);
    }

    boolean hasArchives() {
        return !archives.isEmpty();
    }

    /** Preserve V2's digest order independently of the display order of chapter titles. */
    Stream<ZipEntry> entries(boolean includeChapters) {
        Stream<ZipEntry> entries = images.stream();
        if (includeChapters) {
            entries = Stream.concat(entries, archives.stream());
        }
        return entries.sorted(Comparator.comparing(ZipEntry::getName, NaturalOrderComparator.INSTANCE));
    }
}
