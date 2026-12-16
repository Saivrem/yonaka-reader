package org.dustyroom.be.iterators;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.book.BookFormat;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.direction.Direction;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.utils.FileUtils;

import java.io.File;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static org.dustyroom.be.utils.FileUtils.getSortedFilesFromParent;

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

    default PageRef switchToNextVolume() {
        return switchVolume(volumeFilter(), Direction.NEXT);
    }

    default PageRef switchToPreviousVolume() {
        return switchVolume(volumeFilter(), Direction.PREV);
    }

    @Override
    default void close() {
    }

    default PageRef switchVolume(Predicate<File> fileType, Direction dir) {
        return switchVolume(findVolume(fileType, dir, true));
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
        return findVolume(volumeFilter(), direction, false);
    }

    /**
     * Find a readable chapter in shelf order, skipping other formats and empty image folders.
     * Manual volume changes wrap. Automatic continuation returns null at a boundary.
     *
     * @throws IllegalStateException if this iterator's source has disappeared from the work
     */
    default File adjacentChapter(LibraryWork work, Direction direction, boolean wrap) {
        List<LibraryChapter> chapters = work.getChapters();
        int index = LibraryInspector.availableChapterIndex(chapters, FileUtils.normalizedPath(getVolumeRoot()));
        BookFormat format = chapters.get(index).getSource().getFormat();

        for (int step = 1; step <= chapters.size(); step++) {
            int target = index + direction.getShift() * step;
            if (!wrap && (target < 0 || target >= chapters.size())) {
                return null;
            }
            LibrarySource candidate = chapters.get(Math.floorMod(target, chapters.size())).getSource();
            if (candidate.getFormat() != format || !LibraryInspector.isAvailable(candidate)) {
                continue;
            }
            File file = new File(candidate.getPath());
            if (!candidate.isDirectory() || FileUtils.containsImages.test(file)) {
                return file;
            }
        }
        return null;
    }

    private Predicate<File> volumeFilter() {
        BookFormat format = ImageIteratorFactory.formatOf(getVolumeRoot());
        return switch (format) {
            case IMAGE -> FileUtils.containsImages;
            case PDF -> FileUtils.isPdf;
            case ZIP, CBZ -> file -> file.isFile() && BookFormat.fromSource(file.getName(), false) == format;
            case UNKNOWN -> _ -> false;
        };
    }

    private File findVolume(Predicate<File> fileType, Direction dir, boolean wrap) {
        File filePath = getVolumeRoot();
        List<File> sortedFiles = getSortedFilesFromParent(filePath, fileType);
        if (sortedFiles.isEmpty()) {
            if (filePath == null || !fileType.test(filePath)) {
                throw new ImageIteratorException(I18n.text("errors.current_volume_no_longer_exists"), filePath);
            }
            return null;
        }

        int currentIndex = sortedFiles.indexOf(filePath);
        if (currentIndex < 0) {
            throw new ImageIteratorException(I18n.text("errors.current_volume_no_longer_exists"), filePath);
        }
        int target = currentIndex + dir.getShift();
        if (!wrap && (target < 0 || target >= sortedFiles.size())) {
            return null;
        }
        return sortedFiles.get(Math.floorMod(target, sortedFiles.size()));
    }
}
