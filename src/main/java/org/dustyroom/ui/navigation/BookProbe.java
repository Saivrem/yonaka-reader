package org.dustyroom.ui.navigation;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.library.CoverKeywords;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.be.utils.FileUtils;
import org.dustyroom.be.utils.NaturalOrderComparator;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Discovers names on the worker without opening neighboring archives or rendering pages. */
@UtilityClass
public class BookProbe {
    private static final Comparator<File> DOCUMENT_ORDER = FileUtils.chapterOrder(File::getName, _ -> true);

    public static ReadingTarget select(File selection, CoverKeywords coverKeywords,
                                       Function<String, Optional<String>> lastVolume) {
        if (!selection.isDirectory()) {
            return new ReadingTarget(selection.getPath(), null, null);
        }

        File root = FileUtils.normalize(selection);
        List<File> volumes = volumesIn(root, coverKeywords);
        if (volumes.isEmpty()) {
            throw new IllegalStateException(I18n.text("errors.no_supported_images_found"));
        }
        File selected = lastVolume.apply(root.getPath())
                .map(File::new)
                .filter(saved -> FileUtils.indexOfFile(volumes, saved) >= 0)
                .orElse(volumes.getFirst());
        return new ReadingTarget(selected.getPath(), null, root.getPath());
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
            Path path = Path.of(target.getSourceId());
            if (!Files.isReadable(path)) {
                return false;
            }

            // Only an explicit file selection may follow a link to the document.
            String openingRoot = target.getOpeningRoot();
            BasicFileAttributes attributes = openingRoot == null
                    ? Files.readAttributes(path, BasicFileAttributes.class)
                    : Files.readAttributes(path, BasicFileAttributes.class, NOFOLLOW_LINKS);
            if (attributes.isSymbolicLink() || (!attributes.isDirectory() && !attributes.isRegularFile())) {
                return false;
            }
            if (openingRoot == null) {
                return true;
            }

            Path root = Path.of(openingRoot);
            Path folder = attributes.isDirectory() ? path : path.getParent();
            return folder != null && path.equals(path.normalize())
                    && (root.equals(folder) || (root.equals(folder.getParent()) && !Files.isSymbolicLink(folder)));
        } catch (IOException | InvalidPathException | SecurityException ignored) {
            return false;
        }
    }

    /** Refresh the order on a volume change so an import or a reconnected disk is immediately visible. */
    public static BookMap inspect(BookSelection selection, PageSource source, ReaderStore store,
                                  CoverKeywords coverKeywords) {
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
        if (target.getOpeningRoot() != null) {
            volumes = volumesIn(new File(target.getOpeningRoot()), coverKeywords);
        } else if (!current.exists()) {
            throw missing();
        } else if (current.isDirectory()) {
            // An image selection grants access to the pages in its folder, never to its parent's contents.
            volumes = List.of(current);
        } else {
            // An explicitly selected link anchors the order in its own folder. Skip other links.
            volumes = FileUtils.children(current.getParentFile())
                    .filter(file -> current.equals(file) || isDocument(file))
                    .sorted(DOCUMENT_ORDER)
                    .toList();
        }
        return BookMap.local(current, volumes, target.getOpeningRoot(), source.getVolumeFilter());
    }

    private static List<File> volumesIn(File root, CoverKeywords coverKeywords) {
        List<File> volumes = new ArrayList<>();
        List<File> children = visibleChildren(root);
        List<File> folders = children
                .stream()
                .filter(File::isDirectory)
                .sorted(Comparator.comparing(File::getName, NaturalOrderComparator.INSTANCE))
                .toList();
        for (File child : folders) {
            addVolumes(child, visibleChildren(child), volumes, false, coverKeywords);
        }
        List<File> ordered = new ArrayList<>();
        addVolumes(root, children, ordered, !volumes.isEmpty(), coverKeywords);
        ordered.addAll(volumes);
        return ordered;
    }

    private static void addVolumes(File folder, List<File> children, List<File> volumes, boolean hasChildVolumes,
                                   CoverKeywords coverKeywords) {
        List<File> documents = children
                .stream()
                .filter(BookProbe::isDocument)
                .sorted(DOCUMENT_ORDER)
                .toList();
        boolean standalone = !hasChildVolumes && documents.isEmpty();
        boolean hasPages = children
                .stream()
                .filter(FileUtils.isImage)
                .anyMatch(file -> standalone || !coverKeywords.matches(file.getName()));
        if (hasPages) {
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
