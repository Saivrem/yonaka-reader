package org.dustyroom.ui.navigation;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.ArchiveIndex;
import org.dustyroom.be.library.ArchiveLayoutException;
import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.library.BookLayout;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.be.sources.PageSourceException;
import org.dustyroom.be.utils.FileUtils;
import org.dustyroom.be.utils.NaturalOrderComparator;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.zip.ZipException;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Discovers volumes on the worker. Only the selected archive or a visited candidate needs its index. */
public final class BookProbe {
    private static final Comparator<File> DOCUMENT_ORDER = FileUtils.chapterOrder(File::getName, _ -> true);

    private File indexed;
    private BasicFileAttributes version;
    private List<String> entries;
    private boolean visitingSiblings;

    public ReadingTarget select(File selection, Function<String, Optional<String>> lastVolume, BooleanSupplier cancelled) {
        File root = FileUtils.normalize(selection);
        if (!root.isDirectory()) {
            List<String> entries = chapters(root, cancelled);
            if (entries.isEmpty()) {
                return new ReadingTarget(root.getPath(), null, null);
            }
            return resume(root, root, entries, lastVolume.apply(root.getPath()));
        }

        List<File> volumes = volumesIn(root);
        if (volumes.isEmpty()) {
            throw new IllegalStateException(I18n.text("errors.no_supported_images_found"));
        }
        Optional<String> saved = lastVolume.apply(root.getPath());
        File selected = saved
                .map(SourceAddress::path)
                .map(File::new)
                .filter(file -> FileUtils.indexOfFile(volumes, file) >= 0)
                .orElse(volumes.getFirst());
        return resume(root, selected, chapters(selected, cancelled), saved);
    }

    private static ReadingTarget resume(File root, File volume, List<String> entries, Optional<String> saved) {
        String entry = null;
        if (!entries.isEmpty()) {
            entry = saved.filter(id -> volume.getPath().equals(SourceAddress.path(id)))
                    .map(SourceAddress::entry)
                    .filter(entries::contains)
                    .orElseGet(entries::getFirst);
        }
        return new ReadingTarget(SourceAddress.key(volume.getPath(), entry), null, root.getPath());
    }

    private List<String> chapters(File volume, BooleanSupplier cancelled) {
        if (!FileUtils.isZipFile.test(volume)) {
            return List.of();
        }
        try {
            BasicFileAttributes current = Files.readAttributes(volume.toPath(), BasicFileAttributes.class);
            if (volume.equals(indexed) && FileUtils.sameVersion(version, current)) {
                return entries;
            }

            List<String> chapters = ArchiveIndex.read(volume, cancelled).getChapters();
            indexed = volume;
            version = current;
            entries = chapters;
            return entries;
        } catch (ArchiveLayoutException layout) {
            throw new PageSourceException(layout.getMessage(), volume, layout);
        } catch (ZipException invalid) {
            String reason = volume.isFile() && volume.length() == 0 ? "errors.emptyFile" : "zip.invalid";
            throw new PageSourceException(I18n.text(reason, volume.getName()), volume, invalid);
        } catch (IOException failure) {
            throw new PageSourceException(I18n.text("zip.open", volume.getName()), volume, failure);
        }
    }

    public static void validate(ReadingTarget target, ReaderStore store) {
        if ((target.getChapterId() != null || target.getOpeningRoot() != null) && !readable(target, store)) {
            throw missing();
        }
    }

    public static boolean isAvailable(BookSelection selection, ReaderStore store) {
        return readable(selection.getTarget(), store) && BookIdentity.matches(selection, store::book);
    }

    /** Resolve the clicked position once, also rejecting menus left open across a replacement. */
    public static BookState resumeRecent(BookSelection selection, ReaderStore store) {
        return store.book(selection).orElseThrow(BookProbe::missing);
    }

    private static boolean readable(ReadingTarget target, ReaderStore store) {
        if (target.getChapterId() != null) {
            return store.librarySource(target.getChapterId())
                    .filter(source -> source.getPath().equals(target.getSourceId()))
                    .filter(LibraryInspector::isAvailable)
                    .isPresent();
        }
        try {
            Path path = Path.of(SourceAddress.path(target.getSourceId()));
            if (!Files.isReadable(path)) {
                return false;
            }

            // Only an explicit file selection may follow a link to the document.
            String openingRoot = target.getOpeningRoot();
            boolean nested = SourceAddress.entry(target.getSourceId()) != null;
            boolean explicit = openingRoot == null || nested && path.toString().equals(openingRoot);
            BasicFileAttributes attributes = explicit
                    ? Files.readAttributes(path, BasicFileAttributes.class)
                    : Files.readAttributes(path, BasicFileAttributes.class, NOFOLLOW_LINKS);
            if (attributes.isSymbolicLink() || (!attributes.isDirectory() && !attributes.isRegularFile())) {
                return false;
            }
            if (nested && !attributes.isRegularFile()) {
                return false;
            }
            if (explicit) {
                return true;
            }

            Path root = Path.of(openingRoot);
            Path folder = attributes.isDirectory() ? path : path.getParent();
            return folder != null && path.equals(path.normalize())
                    && (root.equals(folder) || (root.equals(folder.getParent()) && !Files.isSymbolicLink(folder)));
        } catch (IOException | IllegalArgumentException | SecurityException ignored) {
            return false;
        }
    }

    /** Recheck the folder or shelf order, preserving the scope of the original direct selection. */
    public BookMap inspect(BookSelection selection, PageSource source, ReaderStore store, BooleanSupplier cancelled) {
        if (!BookIdentity.matches(selection, store::book)) {
            throw missing();
        }
        ReadingTarget target = selection.getTarget();
        File current = source.getVolumeRoot();
        if (target.getChapterId() != null) {
            List<LibraryChapter> chapters = store.seriesChapters(target.getChapterId());
            return BookMap.library(target, chapters, source.getVolumeFilter());
        }

        List<File> volumes;
        String root = visitingSiblings ? null : target.getOpeningRoot();
        if (SourceAddress.entry(target.getSourceId()) != null && current.getPath().equals(root)) {
            volumes = List.of(current);
        } else if (root != null) {
            volumes = volumesIn(new File(root));
        } else if (!current.exists()) {
            throw missing();
        } else if (current.isDirectory()) {
            // An image selection grants access to the pages in its folder, never to its parent's contents.
            volumes = List.of(current);
        } else {
            // An explicitly selected link anchors the order in its own folder. Skip other links.
            visitingSiblings = true;
            volumes = FileUtils.children(current.getParentFile())
                    .filter(file -> current.equals(file) || isDocument(file))
                    .sorted(DOCUMENT_ORDER)
                    .toList();
        }
        return BookMap.local(current, volumes, target, root, source.getVolumeFilter(),
                volume -> chapters(volume, cancelled));
    }

    private static List<File> volumesIn(File root) {
        List<File> volumes = new ArrayList<>();
        List<File> children = visibleChildren(root);
        List<File> folders = children
                .stream()
                .filter(File::isDirectory)
                .sorted(Comparator.comparing(File::getName, NaturalOrderComparator.INSTANCE))
                .toList();
        for (File child : folders) {
            addVolumes(child, visibleChildren(child), volumes, false);
        }
        List<File> ordered = new ArrayList<>();
        addVolumes(root, children, ordered, !volumes.isEmpty());
        ordered.addAll(volumes);
        return ordered;
    }

    private static void addVolumes(File folder, List<File> children, List<File> volumes, boolean hasChildVolumes) {
        List<File> documents = children
                .stream()
                .filter(BookProbe::isDocument)
                .sorted(DOCUMENT_ORDER)
                .toList();
        boolean images = children
                .stream()
                .anyMatch(FileUtils.isImage);
        if (BookLayout.of(images, hasChildVolumes || !documents.isEmpty()) == BookLayout.PAGES) {
            volumes.add(folder);
        }
        volumes.addAll(documents);
    }

    private static List<File> visibleChildren(File folder) {
        return FileUtils.children(folder)
                .filter(BookProbe::visible)
                .toList();
    }

    private static boolean visible(File file) {
        String name = file.getName();
        return FileUtils.isBookEntry(name) && !Files.isSymbolicLink(file.toPath()) && file.canRead();
    }

    private static boolean isDocument(File file) {
        return FileUtils.bookFormat(file.getName()).isDocument()
                && Files.isRegularFile(file.toPath(), NOFOLLOW_LINKS);
    }

    private static IllegalStateException missing() {
        return new IllegalStateException(I18n.text("errors.current_volume_no_longer_exists"));
    }
}
