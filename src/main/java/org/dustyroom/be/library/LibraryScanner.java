package org.dustyroom.be.library;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.dustyroom.be.models.book.BookFormat;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.ScanProgress;
import org.dustyroom.be.utils.FileUtils;
import org.dustyroom.be.utils.NaturalOrderComparator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.FileImageInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.zip.ZipException;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Scans the selected directory, its titles and one level of volumes below each title. */
public final class LibraryScanner {
    private static final Comparator<Path> BY_NAME =
            Comparator.comparing(path -> path.getFileName().toString(), NaturalOrderComparator.INSTANCE);

    /**
     * Lists files without opening books, then reports each source as soon as it passes verification.
     * The caller owns persistence and receives events synchronously on the scanning thread.
     *
     * @throws IOException if the selected directory cannot be listed
     * @throws CancellationException if the caller cancels or interrupts the scan
     */
    public void scan(Path directory, BooleanSupplier cancelled, Consumer<ScanProgress> progress) throws IOException {
        scan(directory, cancelled, progress, _ -> {});
    }

    /**
     * Notifies the caller of the resolved directory after successful discovery, even if it is empty.
     *
     * @throws IOException if the selected directory cannot be listed
     * @throws CancellationException if the caller cancels or interrupts the scan
     */
    public void scan(Path directory, BooleanSupplier cancelled, Consumer<ScanProgress> progress,
                     Consumer<Path> listedDirectory) throws IOException {
        scanWithOwnership(directory, cancelled, progress, root -> {
            listedDirectory.accept(root);
            return new LibraryOwnership(List.of());
        });
    }

    /** Load existing owners after discovery so a repeat import keeps volumes already owned by a folder. */
    public void scanWithOwnership(Path directory, BooleanSupplier cancelled, Consumer<ScanProgress> progress,
                                  Function<Path, LibraryOwnership> listedDirectory) throws IOException {
        checkCancelled(cancelled);
        Path root = LibraryPaths.realDirectory(directory);
        Set<Path> roots = Set.of(root);
        Map<Path, List<Path>> folders = new LinkedHashMap<>();
        discover(root, roots, folders, 0, true, cancelled, progress);
        checkCancelled(cancelled);
        LibraryOwnership ownership = listedDirectory.apply(root);
        verify(root, roots, folders, List.of(), _ -> null, ownership::keepDocument, cancelled, progress);
    }

    /**
     * Verifies one work from scratch before replacing its shelf entry. A document is checked
     * alone. A directory includes only its own pages and documents and its immediate volumes.
     *
     * @throws IOException if a chapter fails verification, a folder is unavailable or no chapters remain
     */
    public LibraryImport rescanWork(Path work) throws IOException {
        return rescanWork(work, Set.of());
    }

    /** Preserve pre-existing image volumes under a folder, excluding independent chapter containers. */
    public LibraryImport rescanWork(Path work, Set<String> retainedDocuments) throws IOException {
        Path root = LibraryPaths.realPath(work);
        Path parent = root.getParent();
        if (parent == null) {
            throw new IOException(root.toString());
        }
        if (LibraryPaths.isRegularFile(root)) {
            BookFormat format = FileUtils.bookFormat(name(root));
            LibraryImport verified = source(parent, parent, root, null);
            if (!format.isDocument() || verifyFile(root, format, verified, (_, _) -> false, () -> false) != null) {
                throw new IOException(root.toString());
            }
            return verified;
        }

        Set<Path> roots = Set.of(parent);
        Map<Path, List<Path>> folders = new LinkedHashMap<>();
        List<LibrarySource> chapters = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        Consumer<ScanProgress> collect = event -> {
            if (event.getAccepted() != null && !isContainer(event.getAccepted())) {
                chapters.addAll(event.getAccepted().getSources());
            } else if (event.getRejection() != null) {
                failed.add(event.getPath());
            }
        };
        discover(root, roots, folders, 0, false, () -> false, collect);
        verify(null, roots, folders, List.of(), _ -> null, (file, _) -> retainedDocuments.contains(file.toString()),
                () -> false, collect);
        if (!failed.isEmpty() || chapters.isEmpty()) {
            throw new IOException(failed.isEmpty() ? root.toString() : failed.getFirst());
        }
        return new LibraryImport(root.toString(), name(root), chapters);
    }

    /**
     * Refreshes the union of the stored roots, reporting absolute paths and shared totals.
     * Each folder is listed once. The outermost root covering a file determines its grouping.
     * An inaccessible root is reported as a folder failure and does not stop other roots.
     *
     * @throws CancellationException if the caller cancels or interrupts the refresh
     */
    public void refresh(List<Path> directories, BooleanSupplier cancelled, Consumer<ScanProgress> progress) {
        refresh(directories, List.of(), cancelled, progress);
    }

    /**
     * Includes stored paths from other platforms as individual folder failures in the same report.
     *
     * @throws CancellationException if the caller cancels or interrupts the refresh
     */
    public void refresh(List<Path> directories, List<String> unreadable, BooleanSupplier cancelled,
                        Consumer<ScanProgress> progress) {
        refresh(directories, unreadable, new LibraryOwnership(List.of()), cancelled, progress);
    }

    /** Reuse prior verification only for readable documents whose size and modification time still match. */
    public void refresh(List<Path> directories, List<String> unreadable, LibraryOwnership ownership,
                        BooleanSupplier cancelled, Consumer<ScanProgress> progress) {
        checkCancelled(cancelled);
        Set<Path> roots = directories
                .stream()
                .map(directory -> refreshRoot(directory, cancelled))
                .sorted(Comparator.comparing(Path::toString, NaturalOrderComparator.INSTANCE))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (roots.isEmpty() && unreadable.isEmpty()) {
            progress.accept(new ScanProgress("", 0, 0, 0, 0, null, 0, null));
            return;
        }

        Map<Path, List<Path>> folders = new LinkedHashMap<>();
        int found = 0;
        for (Path root : roots) {
            try {
                found = discover(root, roots, folders, found, false, cancelled, progress);
            } catch (IOException exception) {
                found += folders.get(root).size();
                progress.accept(new ScanProgress(root.toString(), folders.size(), -1, found, -1, null, 0, "scan.failedFolder"));
            }
        }
        verify(null, roots, folders, unreadable, ownership::stamp, ownership::keepDocument, cancelled, progress);
    }

    private static Path refreshRoot(Path directory, BooleanSupplier cancelled) {
        checkCancelled(cancelled);
        try {
            return LibraryPaths.realDirectory(directory);
        } catch (IOException exception) {
            // Discovery rechecks every component and reports unavailable folders in normal scan order.
            return directory.toAbsolutePath().normalize();
        }
    }

    private void verify(Path selected, Set<Path> roots, Map<Path, List<Path>> folders,
                        List<String> unreadable, Function<Path, String> stamps, BiPredicate<Path, String> keepDocument,
                        BooleanSupplier cancelled, Consumer<ScanProgress> progress) {
        excludeArtwork(folders, cancelled);
        int total = folders.values()
                .stream()
                .mapToInt(List::size)
                .sum();
        int totalFolders = folders.size() + unreadable.size();
        int done = 0;
        for (String path : unreadable) {
            checkCancelled(cancelled);
            done++;
            progress.accept(new ScanProgress(path, done, totalFolders, 0, total, null, 0, "scan.failedFolder"));
        }
        int files = 0;
        for (Map.Entry<Path, List<Path>> entry : folders.entrySet()) {
            checkCancelled(cancelled);
            Path folder = entry.getKey();
            Path root = groupingRoot(roots, folder);
            List<Path> contents = entry.getValue();

            // Decide before publishing the first chapter, keeping each file's format for verification.
            Map<Path, BookFormat> formats = HashMap.newHashMap(contents.size());
            Set<BookFormat> supported = EnumSet.noneOf(BookFormat.class);
            for (Path file : contents) {
                checkCancelled(cancelled);
                BookFormat format = FileUtils.bookFormat(name(file));
                formats.put(file, format);
                supported.add(format);
            }
            // A chapter container is a separate book even beside a PDF. Inspect archives
            // early only when their classification can change the folder's mixed-format decision.
            Map<Path, LibraryImport> containers = new HashMap<>();
            if (supported.size() > 1 && supported.contains(BookFormat.ARCHIVE)) {
                boolean ordinary = false;
                for (Path file : contents) {
                    if (formats.get(file) != BookFormat.ARCHIVE) {
                        continue;
                    }
                    checkCancelled(cancelled);
                    LibraryImport candidate = source(root, folder, file, stamps.apply(file));
                    String reason = verifyFile(file, BookFormat.ARCHIVE, candidate, keepDocument, cancelled);
                    if (reason == null && isContainer(candidate)) {
                        containers.put(file, candidate);
                    } else {
                        ordinary = true;
                    }
                }
                if (!ordinary) {
                    supported.remove(BookFormat.ARCHIVE);
                }
            }
            boolean mixed = supported.size() > 1;
            contents.sort(FileUtils.chapterOrder(LibraryScanner::name, file -> formats.get(file).isDocument()));

            int images = 0;
            for (Path file : contents) {
                checkCancelled(cancelled);
                String path = displayPath(selected, file);
                progress.accept(new ScanProgress(path, done, totalFolders, files, total, null, 0, null));
                checkCancelled(cancelled);

                BookFormat format = formats.get(file);
                LibraryImport accepted = containers.get(file);
                String reason;
                if (accepted != null) {
                    String stamp = accepted.getSources().getFirst().getStamp();
                    reason = LibraryPaths.isRegularFile(file) && LibraryStamp.isCurrent(file, stamp)
                            ? null : "scan.unreadable";
                } else if (mixed) {
                    reason = "scan.mixedFormats";
                } else {
                    if (format.isDocument()) {
                        accepted = source(root, folder, file, stamps.apply(file));
                    }
                    reason = verifyFile(file, format, accepted, keepDocument, cancelled);
                }
                checkCancelled(cancelled);
                if (reason != null) {
                    accepted = null;
                } else if (format == BookFormat.IMAGE) {
                    images++;
                }
                files++;
                progress.accept(new ScanProgress(path, done, totalFolders, files, total, accepted,
                        accepted == null ? 0 : 1, reason));
            }

            checkCancelled(cancelled);
            done++;
            String stamp = images == 0 ? null : LibraryStamp.of(folder);
            LibraryImport group = stamp == null ? null : source(root, folder, folder, stamp);
            String reason = images > 0 && group == null ? "scan.unreadable" : null;
            progress.accept(new ScanProgress(displayPath(selected, folder), done, totalFolders, files, total,
                    group, group == null ? 0 : images, reason));
        }
        checkCancelled(cancelled);
    }

    /** Only populated branches count. An empty subfolder must not hide the pages above it. */
    private static void excludeArtwork(Map<Path, List<Path>> folders, BooleanSupplier cancelled) {
        Set<Path> parents = new HashSet<>();
        for (Path folder : new ArrayList<>(folders.keySet()).reversed()) {
            checkCancelled(cancelled);
            List<Path> files = folders.get(folder);
            boolean documents = parents.contains(folder);
            boolean images = false;
            for (Path file : files) {
                checkCancelled(cancelled);
                BookFormat format = FileUtils.bookFormat(name(file));
                documents |= format.isDocument();
                images |= format == BookFormat.IMAGE;
            }

            BookLayout layout = BookLayout.of(images, documents);
            if (layout != BookLayout.EMPTY) {
                parents.add(folder.getParent());
            }
            if (layout == BookLayout.VOLUMES && images) {
                files.removeIf(file -> FileUtils.isSupportedImage(name(file)));
            }
        }
    }

    private static Path groupingRoot(Set<Path> roots, Path folder) {
        Path parent = folder.getParent();
        if (parent == null) {
            return folder;
        }
        Path grandparent = parent.getParent();
        if (grandparent != null && roots.contains(grandparent)) {
            return grandparent;
        }
        return roots.contains(parent) ? parent : folder;
    }

    private static int discover(Path start, Set<Path> roots, Map<Path, List<Path>> folders, int found,
                                boolean relative, BooleanSupplier cancelled, Consumer<ScanProgress> progress) throws IOException {
        Deque<Path> pending = new ArrayDeque<>();
        pending.add(start);
        while (!pending.isEmpty()) {
            checkCancelled(cancelled);
            Path folder = pending.removeFirst();
            if (folders.containsKey(folder)) {
                continue;
            }
            String path = displayPath(relative ? start : null, folder);
            List<Path> children = new ArrayList<>();
            List<Path> files = new ArrayList<>();
            folders.put(folder, files);
            progress.accept(new ScanProgress(path, folders.size(), -1, found, -1, null, 0, null));

            boolean descend = roots.contains(folder) || roots.contains(folder.getParent());
            try {
                if (!LibraryPaths.isDirectory(folder)) {
                    throw new NoSuchFileException(folder.toString());
                }
                try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder)) {
                    for (Path entry : entries) {
                        checkCancelled(cancelled);
                        String entryName = name(entry);
                        if (ignored(entryName)) {
                            continue;
                        }

                        BasicFileAttributes attributes = attributes(entry);
                        if (attributes == null || attributes.isRegularFile()) {
                            if (FileUtils.bookFormat(entryName) == BookFormat.UNKNOWN) {
                                continue;
                            }
                            files.add(entry);
                            found++;
                            progress.accept(new ScanProgress(path, folders.size(), -1, found, -1, null, 0, null));
                        } else if (descend && attributes.isDirectory()) {
                            children.add(entry);
                        }
                    }
                } catch (DirectoryIteratorException exception) {
                    throw exception.getCause();
                }
            } catch (IOException exception) {
                if (folder.equals(start)) {
                    throw exception;
                }
                progress.accept(new ScanProgress(path, folders.size(), -1, found, -1, null, 0, "scan.failedFolder"));
            }
            children.sort(BY_NAME.reversed());
            children.forEach(pending::addFirst);
        }
        return found;
    }

    private static BasicFileAttributes attributes(Path entry) {
        try {
            return Files.readAttributes(entry, BasicFileAttributes.class, NOFOLLOW_LINKS);
        } catch (IOException exception) {
            // Retry this entry at verification time without abandoning its siblings.
            return null;
        }
    }

    private static boolean ignored(String name) {
        return !FileUtils.isBookEntry(name) || BookMarker.isMarker(name)
                || name.equalsIgnoreCase("Thumbs.db") || name.equalsIgnoreCase("desktop.ini");
    }

    private static String displayPath(Path selected, Path path) {
        if (selected == null) {
            return path.toString();
        }
        return selected.equals(path) ? "." : selected.relativize(path).toString();
    }

    private static String name(Path path) {
        Path filename = path.getFileName();
        return filename == null || filename.toString().isBlank() ? path.toString() : filename.toString();
    }

    private static LibraryImport source(Path root, Path folder, Path source, String stamp) {
        Path work = folder;
        String title = name(source);
        if (folder.equals(root)) {
            work = source;
        } else if (!root.equals(folder.getParent())) {
            work = folder.getParent();
            if (!source.equals(folder)) {
                title = name(folder) + "/" + title;
            }
        }

        LibrarySource chapter = new LibrarySource(source.toString(), title, source.equals(folder)).setStamp(stamp);
        return new LibraryImport(work.toString(), name(work), List.of(chapter));
    }

    /** Verify a page or document and attach the fresh stamp before publishing an accepted chapter. */
    private String verifyFile(Path file, BookFormat format, LibraryImport document,
                              BiPredicate<Path, String> keepDocument, BooleanSupplier cancelled) {
        BasicFileAttributes attributes = LibraryPaths.bookAttributes(file);
        if (attributes == null || !attributes.isRegularFile() || !Files.isReadable(file)) {
            return "scan.unreadable";
        }
        try {
            if (document == null) {
                return checkImage(file);
            }
            LibrarySource chapter = document.getSources().getFirst();
            if (chapter.getStamp() != null) {
                return null;
            }
            if (format == BookFormat.ARCHIVE) {
                return checkArchive(file, attributes, document, keepDocument, cancelled);
            }

            String reason = checkPdf(file);
            if (reason != null) {
                return reason;
            }
            checkCancelled(cancelled);
            chapter.setStamp(LibraryStamp.of(file));
            return chapter.getStamp() == null ? "scan.unreadable" : null;
        } catch (InvalidPasswordException exception) {
            return "scan.password";
        } catch (IOException | UncheckedIOException | SecurityException exception) {
            return "scan.unreadable";
        }
    }

    private static boolean isContainer(LibraryImport document) {
        return SourceAddress.entry(document.getSources().getFirst().getPath()) != null;
    }

    private String checkArchive(Path file, BasicFileAttributes attributes, LibraryImport document,
                                BiPredicate<Path, String> keepDocument, BooleanSupplier cancelled) throws IOException {
        try {
            ArchiveIndex index = ArchiveIndex.read(file.toFile(), cancelled);
            boolean chapters = !index.getChapters().isEmpty() && (!index.hasImages() || !keepDocument.test(file, document.getRoot()));
            String stamp = LibraryStamp.archive(index, attributes, chapters);
            BasicFileAttributes current = LibraryPaths.bookAttributes(file);
            if (current == null || !current.isRegularFile() || !FileUtils.sameVersion(attributes, current)) {
                return "scan.unreadable";
            }
            if (stamp == null) {
                return "scan.noPages";
            }
            if (!chapters) {
                document.getSources().getFirst().setStamp(stamp);
                return null;
            }

            List<LibrarySource> sources = new ArrayList<>(index.getChapters().size());
            for (String entry : index.getChapters()) {
                checkCancelled(cancelled);
                String key = SourceAddress.key(file.toString(), entry);
                sources.add(new LibrarySource(key, SourceAddress.name(key), false).setStamp(stamp));
            }
            document.setRoot(file.toString()).setTitle(name(file)).setSources(sources);
            return null;
        } catch (ArchiveLayoutException unsupported) {
            return "scan.archiveLayout";
        } catch (ZipException | IllegalArgumentException exception) {
            return "scan.invalidArchive";
        }
    }

    private static String checkPdf(Path file) throws IOException {
        try (PDDocument pdf = Loader.loadPDF(file.toFile())) {
            return pdf.getNumberOfPages() > 0 ? null : "scan.noPages";
        } catch (InvalidPasswordException | FileNotFoundException | AccessDeniedException | NoSuchFileException exception) {
            throw exception;
        } catch (IOException | IllegalArgumentException exception) {
            return "scan.invalidPdf";
        }
    }

    private static String checkImage(Path file) throws IOException {
        try (FileImageInputStream input = new FileImageInputStream(file.toFile())) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return "scan.invalidImage";
            }

            ImageReader reader = readers.next();
            try {
                String extension = FileUtils.extensionOf(name(file)).orElseThrow();
                if (extension.equals("jpg")) {
                    extension = "jpeg";
                }
                if (!extension.equalsIgnoreCase(reader.getFormatName())) {
                    return "scan.mismatch";
                }
                reader.setInput(input, true, true);
                if (reader.getWidth(0) <= 0 || reader.getHeight(0) <= 0) {
                    return "scan.invalidImage";
                }
                return null;
            } finally {
                reader.dispose();
            }
        } catch (FileNotFoundException exception) {
            throw exception;
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException exception) {
            return "scan.invalidImage";
        }
    }

    private static void checkCancelled(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) {
            throw new CancellationException();
        }
    }
}
