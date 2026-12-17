package org.dustyroom.be.iterators;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.direction.Direction;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.utils.FileUtils;

import java.io.File;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.function.Supplier;

public interface ImageIterator extends AutoCloseable {
    void init();

    File getVolumeRoot();

    void setFile(File file);

    Picture next();

    Picture prev();

    Picture first();

    Picture last();

    Picture nextVol();

    Picture prevVol();

    List<PageRef> pages();

    int initialPageIndex();

    Picture load(PageRef page);

    default Picture load(PageRef page, int maxWidth, int maxHeight) {
        return load(page);
    }

    /** Captures a read that owns its resources and may run after the iterator changes volume or closes. */
    Supplier<Picture> detachedLoad(PageRef page);

    default Supplier<Picture> detachedLoad(PageRef page, int maxWidth, int maxHeight) {
        return detachedLoad(page);
    }

    default AnimationClip animation(PageRef page) {
        return null;
    }

    /** Matches volumes readable by this iterator, including the current one. */
    Predicate<File> volumeFilter();

    default PageRef switchToNextVolume() {
        return switchVolume(adjacentVolume(Direction.NEXT, true, List.of()));
    }

    default PageRef switchToPreviousVolume() {
        return switchVolume(adjacentVolume(Direction.PREV, true, List.of()));
    }

    @Override
    default void close() {
    }

    /** Opens the selected volume and returns its initial page, or null if there is no target or page. */
    default PageRef switchVolume(File target) {
        if (target == null) {
            return null;
        }
        setFile(target);
        init();
        List<PageRef> pages = pages();
        return pages.isEmpty() ? null : pages.get(initialPageIndex());
    }

    default File adjacentVolume(Direction direction) {
        return adjacentVolume(direction, false, List.of());
    }

    /**
     * Finds a compatible neighbor in shelf order, or local folder order when no series was supplied.
     * Checks candidates on demand so a step does not probe every volume on the drive.
     * Returns null at an unwrapped boundary or when no other volume is available.
     *
     * @throws ImageIteratorException if the current local volume disappeared
     * @throws IllegalStateException if the selected chapter disappeared from the shelf
     */
    default File adjacentVolume(Direction direction, boolean wrap, List<LibraryChapter> chapters) {
        File current = getVolumeRoot();
        Predicate<File> accepts = volumeFilter();
        int index;
        int size;
        IntFunction<File> candidate;
        if (chapters.isEmpty()) {
            List<File> siblings = FileUtils.getSortedFilesFromParent(current, _ -> true);
            index = siblings.indexOf(current);
            if (!accepts.test(current) || (index < 0 && !siblings.isEmpty())) {
                throw new ImageIteratorException(I18n.text("errors.current_volume_no_longer_exists"), current);
            }
            size = siblings.size();
            candidate = siblings::get;
        } else {
            index = LibraryInspector.availableChapterIndex(chapters, FileUtils.normalizedPath(current));
            size = chapters.size();
            candidate = position -> LibraryInspector.availableFile(chapters.get(position).getSource());
        }

        for (int step = 1; step < size; step++) {
            int target = index + direction.getShift() * step;
            if (!wrap && (target < 0 || target >= size)) {
                break;
            }
            File file = candidate.apply(Math.floorMod(target, size));
            if (file != null && accepts.test(file)) {
                return file;
            }
        }
        return null;
    }
}
