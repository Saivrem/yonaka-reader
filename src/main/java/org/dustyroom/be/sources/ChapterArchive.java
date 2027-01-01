package org.dustyroom.be.sources;

import lombok.extern.slf4j.Slf4j;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.LibraryPaths;
import org.dustyroom.be.utils.FileUtils;
import org.dustyroom.be.utils.NaturalOrderComparator;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Semaphore;
import java.util.function.BooleanSupplier;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** A seekable copy shared by the open chapter and only those reads that have actually started. */
@Slf4j
final class ChapterArchive {
    private static final int MAX_ENTRIES = 1_000_000;
    private static final int MAX_KEY_CHARS = 64 * 1024 * 1024;
    private static final int MAX_CHAPTER_BYTES = 512 * 1024 * 1024;
    private static final int MAX_PAGE_BYTES = 128 * 1024 * 1024;
    // Allow the current chapter and a replacement to coexist without waiting for earlier readers.
    private static final Semaphore SPACE = new Semaphore(2 * MAX_CHAPTER_BYTES);

    private final File outer;
    private final String entry;
    private final Path directory;
    private final DocumentVersion version;
    private final Path openingRoot;
    private Path resolvedRoot;
    private long checksum = -1;
    private ZipFile archive;
    private Path copy;
    private int reserved;
    private int users;

    ChapterArchive(File outer, String entry, Path directory, Path openingRoot, BooleanSupplier cancelled) {
        this.outer = outer;
        this.entry = entry;
        this.directory = directory;
        this.openingRoot = openingRoot;
        version = new DocumentVersion(outer);
        retain(cancelled);
    }

    /** Charge each key before retaining it. Include non-image entries in cancellation checks. */
    SortedSet<String> images(BooleanSupplier cancelled) {
        if (archive.size() > MAX_ENTRIES) {
            throw new PageSourceException(I18n.text("scan.invalidArchive"), outer);
        }

        SortedSet<String> names = new TreeSet<>(NaturalOrderComparator.INSTANCE);
        Enumeration<? extends ZipEntry> entries = archive.entries();
        int remaining = MAX_KEY_CHARS;
        boolean readable = false;
        while (entries.hasMoreElements()) {
            checkCancelled(cancelled);
            ZipEntry page = entries.nextElement();
            if (!FileUtils.isImageEntry(page)) {
                continue;
            }
            String name = page.getName();
            remaining -= name.length();
            if (remaining < 0 || !names.add(name)) {
                throw new PageSourceException(I18n.text("scan.invalidArchive"), outer);
            }
            readable |= validSize(page);
        }

        // Reimport must reject an unreadable replacement before retiring saved positions.
        if (!names.isEmpty() && !readable) {
            throw new PageSourceException(I18n.text("zip.corrupt", names.getFirst()), outer);
        }
        return names;
    }

    private static boolean validSize(ZipEntry page) {
        return page.getSize() > 0 && page.getSize() <= MAX_PAGE_BYTES;
    }

    ChapterInput open(String name, BooleanSupplier cancelled) throws IOException {
        retain(cancelled);
        try {
            ZipEntry page = archive.getEntry(name);
            if (page == null || !FileUtils.isImageEntry(page)) {
                throw new PageSourceException(I18n.text("zip.missing", name), outer);
            }
            if (!validSize(page)) {
                throw new PageSourceException(I18n.text("zip.corrupt", name), outer);
            }
            return new ChapterInput(archive.getInputStream(page), page.getSize(), this, cancelled);
        } catch (IOException | RuntimeException | Error failure) {
            release();
            throw failure;
        }
    }

    private synchronized void retain(BooleanSupplier cancelled) {
        checkCancelled(cancelled);
        version.verify();
        if (archive == null) {
            try {
                extract(cancelled);
            } catch (IOException failure) {
                discard();
                throw new PageSourceException(I18n.text("zip.open", entry), outer, failure);
            } catch (RuntimeException | Error failure) {
                discard();
                throw failure;
            }
        }
        users++;
    }

    /** Follow aliases only in the explicitly selected path. Detached reads must find the same target. */
    private Path archivePath() throws IOException {
        Path path = outer.toPath();
        if (openingRoot != null && path.startsWith(openingRoot)) {
            Path current = openingRoot.toRealPath();
            if (resolvedRoot != null && !resolvedRoot.equals(current)) {
                throw new IOException("Archive selection changed");
            }
            resolvedRoot = current;
            path = current.resolve(openingRoot.relativize(path));
        }
        return LibraryPaths.realPath(path);
    }

    private void extract(BooleanSupplier cancelled) throws IOException {
        try (ZipFile container = new ZipFile(archivePath().toFile())) {
            version.verify();
            ZipEntry chapter = container.getEntry(entry);
            if (chapter == null || !FileUtils.isSupportedArchive(chapter.getName())) {
                throw new PageSourceException(I18n.text("zip.missing", entry), outer);
            }
            if (checksum != -1 && checksum != chapter.getCrc()) {
                throw new PageSourceException(I18n.text("ui.moved_missing_or_unavailable"), outer);
            }

            long size = chapter.getSize();
            if (size < 0) {
                throw new PageSourceException(I18n.text("zip.open", entry), outer);
            }
            if (size == 0) {
                throw new PageSourceException(I18n.text("errors.emptyFile", entry), outer);
            }
            if (size > MAX_CHAPTER_BYTES) {
                throw new PageSourceException(I18n.text("zip.largeChapter", entry, MAX_CHAPTER_BYTES / 1024 / 1024), outer);
            }
            if (!SPACE.tryAcquire((int) size)) {
                throw new PageSourceException(I18n.text("zip.busy", entry), outer);
            }
            reserved = (int) size;
            checksum = chapter.getCrc();
            copy = Files.createTempFile(directory, "yonaka-chapter-", ".zip");
            try (InputStream input = container.getInputStream(chapter);
                 OutputStream output = Files.newOutputStream(copy)) {
                copyChapter(input, output, cancelled);
            }
        }
        checkCancelled(cancelled);
        version.verify();
        archive = new ZipFile(copy.toFile(), ZipFile.OPEN_READ | ZipFile.OPEN_DELETE);
        // OPEN_DELETE now owns removal. A path reused after Unix unlink is no longer ours.
        copy = null;
    }

    private void copyChapter(InputStream input, OutputStream output, BooleanSupplier cancelled) throws IOException {
        CRC32 crc = new CRC32();
        byte[] buffer = new byte[64 * 1024];
        int left = reserved;
        int count;
        while ((count = input.read(buffer)) != -1) {
            checkCancelled(cancelled);
            if (count > left) {
                throw new PageSourceException(I18n.text("scan.invalidArchive"), outer);
            }
            output.write(buffer, 0, count);
            crc.update(buffer, 0, count);
            left -= count;
        }
        if (left != 0 || checksum != crc.getValue()) {
            throw new PageSourceException(I18n.text("scan.invalidArchive"), outer);
        }
    }

    static void checkCancelled(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) {
            throw new CancellationException();
        }
    }

    synchronized void release() {
        users--;
        if (users == 0) {
            discard();
        }
    }

    private void discard() {
        if (archive != null) {
            try {
                archive.close();
            } catch (IOException failure) {
                log.warn("Cannot close chapter {} in {}", entry, outer, failure);
            }
            archive = null;
        }
        if (copy != null) {
            try {
                Files.deleteIfExists(copy);
            } catch (IOException failure) {
                log.warn("Cannot delete temporary chapter {} from {}", entry, outer, failure);
            }
            copy = null;
        }
        SPACE.release(reserved);
        reserved = 0;
    }
}
