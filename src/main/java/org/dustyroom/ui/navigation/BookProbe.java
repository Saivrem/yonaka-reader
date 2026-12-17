package org.dustyroom.ui.navigation;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.library.CoverImage;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.be.utils.FileUtils;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** Discovers names on the worker without opening neighboring archives or rendering pages. */
@UtilityClass
public class BookProbe {
    public static ReadingTarget select(File selection, Function<String, Optional<String>> lastVolume) {
        if (!selection.isDirectory()) {
            return new ReadingTarget(selection.getPath(), null, null);
        }

        File root = FileUtils.normalize(selection);
        List<File> volumes = volumesIn(root);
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

    /** Direct cards already carry the saved UUID. Inspecting a history snapshot need not reload every position. */
    public static boolean isAvailable(BookSelection selection, ReaderStore store) {
        return readable(selection.getTarget(), store) && BookIdentity.matches(selection);
    }

    /** Resolve the clicked position once, also rejecting menus left open across a replacement. */
    public static BookState resumeRecent(BookSelection selection, ReaderStore store) {
        if (!BookIdentity.matches(selection)) {
            throw missing();
        }
        return store.book(selection.getTarget()).orElseThrow(BookProbe::missing);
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
            if (!Files.isReadable(path) || (!Files.isDirectory(path) && !Files.isRegularFile(path))) {
                return false;
            }
            if (target.getOpeningRoot() == null) {
                return true;
            }
            Path root = Path.of(target.getOpeningRoot());
            Path folder = Files.isDirectory(path) ? path : path.getParent();
            return folder != null && path.equals(path.normalize()) && !Files.isSymbolicLink(path)
                    && (root.equals(folder) || (root.equals(folder.getParent()) && !Files.isSymbolicLink(folder)));
        } catch (InvalidPathException | SecurityException ignored) {
            return false;
        }
    }

    /** Refresh the order on a volume change so an import or a reconnected disk is immediately visible. */
    public static BookMap inspect(BookSelection selection, PageSource source, ReaderStore store) {
        if (!BookIdentity.matches(selection)) {
            throw missing();
        }
        ReadingTarget target = selection.getTarget();
        File current = source.getVolumeRoot();
        if (target.getChapterId() != null) {
            List<LibraryChapter> chapters = store.seriesChapters(target.getChapterId());
            return BookMap.library(target, chapters, source.volumeFilter());
        }

        List<File> volumes;
        if (target.getOpeningRoot() != null) {
            volumes = volumesIn(new File(target.getOpeningRoot()));
        } else if (!current.exists()) {
            throw missing();
        } else if (current.isDirectory()) {
            // An image selection grants access to the pages in its folder, never to its parent's contents.
            volumes = List.of(current);
        } else {
            // An explicitly selected link anchors the order in its own folder. Skip other links.
            volumes = FileUtils.getSortedFilesFromParent(current, file -> current.equals(file) || isDocument(file));
        }
        return BookMap.local(current, volumes, target.getOpeningRoot(), source.volumeFilter());
    }

    private static List<File> volumesIn(File root) {
        List<File> volumes = new ArrayList<>();
        List<File> children = FileUtils.getSortedFiles(root, BookProbe::visible);
        for (File child : children) {
            if (child.isDirectory()) {
                addVolumes(child, FileUtils.getSortedFiles(child, BookProbe::visible), volumes, false);
            }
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
                .toList();
        boolean standalone = !hasChildVolumes && documents.isEmpty();
        boolean hasPages = children
                .stream()
                .filter(FileUtils.isImage)
                .anyMatch(file -> standalone || !CoverImage.isCover(file.getName()));
        if (hasPages) {
            volumes.add(folder);
        }
        volumes.addAll(documents);
    }

    private static boolean visible(File file) {
        String name = file.getName();
        return FileUtils.isBookEntry(name) && !Files.isSymbolicLink(file.toPath()) && file.canRead();
    }

    private static boolean isDocument(File file) {
        return !Files.isSymbolicLink(file.toPath()) && (FileUtils.isZipFile.test(file) || FileUtils.isPdf.test(file));
    }

    private static IllegalStateException missing() {
        return new IllegalStateException(I18n.text("errors.current_volume_no_longer_exists"));
    }
}
