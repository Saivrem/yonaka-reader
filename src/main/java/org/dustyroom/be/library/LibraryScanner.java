package org.dustyroom.be.library;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.ScanProgress;
import org.dustyroom.be.utils.Constants;
import org.dustyroom.be.utils.FileUtils;
import org.dustyroom.be.utils.NaturalOrderComparator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.FileImageInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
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
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Scans the selected directory, its titles and one level of volumes below each title. */
public final class LibraryScanner {
    private static final Comparator<Path> BY_NAME = Comparator.comparing(LibraryScanner::name, NaturalOrderComparator.INSTANCE);

    /**
     * Lists files without opening books, then reports each source as soon as it passes verification.
     * The caller owns persistence and receives events synchronously on the scanning thread.
     *
     * @throws IOException if the selected directory cannot be listed
     * @throws CancellationException if the caller cancels or interrupts the scan
     */
    public void scan(Path directory, BooleanSupplier cancelled, Consumer<ScanProgress> progress) throws IOException {
        checkCancelled(cancelled);
        Path root = directory.toAbsolutePath().normalize();
        if (!Files.isDirectory(root, NOFOLLOW_LINKS)) {
            throw new IOException(I18n.text("errors.select_a_real_folder_not_a_symbolic_link"));
        }

        Map<Path, List<Path>> folders = discover(root, cancelled, progress);
        int total = folders.values()
                .stream()
                .mapToInt(List::size)
                .sum();
        int done = 0;
        int files = 0;
        for (Map.Entry<Path, List<Path>> entry : folders.entrySet()) {
            Path folder = entry.getKey();
            int images = 0;
            for (Path file : entry.getValue()) {
                checkCancelled(cancelled);
                String path = root.relativize(file).toString();
                progress.accept(new ScanProgress(path, done, folders.size(), files, total, null, 0, null));
                checkCancelled(cancelled);

                String reason = rejection(root, file, cancelled);
                checkCancelled(cancelled);
                LibraryImport accepted = null;
                if (reason == null) {
                    if (FileUtils.isSupportedImage(name(file))) {
                        images++;
                    } else {
                        accepted = source(root, folder, file);
                    }
                }
                files++;
                progress.accept(new ScanProgress(path, done, folders.size(), files, total, accepted,
                        accepted == null ? 0 : 1, reason));
            }

            checkCancelled(cancelled);
            done++;
            LibraryImport group = images == 0 ? null : source(root, folder, folder);
            progress.accept(new ScanProgress(relative(root, folder), done, folders.size(), files, total, group, images, null));
        }
        checkCancelled(cancelled);
    }

    private static Map<Path, List<Path>> discover(Path root, BooleanSupplier cancelled,
                                                  Consumer<ScanProgress> progress) throws IOException {
        Map<Path, List<Path>> folders = new LinkedHashMap<>();
        Deque<Path> pending = new ArrayDeque<>();
        pending.add(root);
        int found = 0;
        while (!pending.isEmpty()) {
            checkCancelled(cancelled);
            Path folder = pending.removeFirst();
            String path = relative(root, folder);
            List<Path> children = new ArrayList<>();
            List<Path> files = new ArrayList<>();
            folders.put(folder, files);
            progress.accept(new ScanProgress(path, folders.size(), -1, found, -1, null, 0, null));

            boolean descend = folder.equals(root) || root.equals(folder.getParent());
            try {
                if (!realFolder(root, folder)) {
                    throw new NoSuchFileException(folder.toString());
                }
                try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder)) {
                    for (Path entry : entries) {
                        checkCancelled(cancelled);
                        if (ignored(name(entry))) {
                            continue;
                        }

                        BasicFileAttributes attributes = attributes(entry);
                        if (attributes == null || attributes.isRegularFile()) {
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
                if (folder.equals(root)) {
                    throw exception;
                }
                progress.accept(new ScanProgress(path, folders.size(), -1, found, -1, null, 0, "scan.failedFolder"));
            }
            children.sort(BY_NAME.reversed());
            children.forEach(pending::addFirst);
            files.sort(BY_NAME);
        }
        return folders;
    }

    private static BasicFileAttributes attributes(Path entry) {
        try {
            return Files.readAttributes(entry, BasicFileAttributes.class, NOFOLLOW_LINKS);
        } catch (IOException exception) {
            // Retry this entry at verification time without abandoning its siblings.
            return null;
        }
    }

    private static boolean realFolder(Path root, Path folder) {
        if (!Files.isDirectory(root, NOFOLLOW_LINKS)) {
            return false;
        }
        if (root.equals(folder)) {
            return true;
        }
        Path parent = folder.getParent();
        return (root.equals(parent) || Files.isDirectory(parent, NOFOLLOW_LINKS))
                && Files.isDirectory(folder, NOFOLLOW_LINKS);
    }

    private static boolean ignored(String name) {
        return name.startsWith("._") || name.equalsIgnoreCase("Thumbs.db") || name.equalsIgnoreCase("desktop.ini")
                || Constants.FILTERED_PATH_PARTS
                        .stream()
                        .anyMatch(name::contains);
    }

    private static String relative(Path root, Path folder) {
        return folder.equals(root) ? "." : root.relativize(folder).toString();
    }

    private static String name(Path path) {
        Path filename = path.getFileName();
        return filename == null || filename.toString().isBlank() ? path.toString() : filename.toString();
    }

    private static LibraryImport source(Path root, Path folder, Path source) {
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

        LibrarySource chapter = new LibrarySource(source.toString(), title, source.equals(folder));
        return new LibraryImport(work.toString(), name(work), List.of(chapter));
    }

    private static String rejection(Path root, Path file, BooleanSupplier cancelled) {
        if (!realFolder(root, file.getParent()) || !Files.isRegularFile(file, NOFOLLOW_LINKS)) {
            return "scan.unreadable";
        }
        String name = name(file);
        try {
            if (FileUtils.isSupportedArchive(name)) {
                return checkArchive(file, cancelled);
            }
            if (FileUtils.isSupportedPdf(name)) {
                return checkPdf(file);
            }
            if (FileUtils.isSupportedImage(name)) {
                return checkImage(file);
            }
            return "scan.unsupported";
        } catch (InvalidPasswordException exception) {
            return "scan.password";
        } catch (ZipException exception) {
            return "scan.invalidArchive";
        } catch (IOException exception) {
            return "scan.unreadable";
        }
    }

    private static String checkArchive(Path file, BooleanSupplier cancelled) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            Iterator<? extends ZipEntry> entries = zip.entries().asIterator();
            while (entries.hasNext()) {
                checkCancelled(cancelled);
                ZipEntry entry = entries.next();
                if (!entry.isDirectory() && FileUtils.isSupportedImage(entry.getName())) {
                    return null;
                }
            }
            return "scan.noPages";
        } catch (IllegalArgumentException exception) {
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
