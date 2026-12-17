package org.dustyroom.ui.navigation;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.utils.FileUtils;

import java.io.File;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.Predicate;

/** A snapshot of volume order for one move. Availability is checked only at visited positions. */
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class BookMap {
    @Getter
    private final int currentIndex;
    @Getter
    private final int size;
    private final IntFunction<ReadingTarget> candidate;

    static BookMap local(File current, List<File> volumes, String root, Predicate<File> accepts) {
        int index = volumes.indexOf(current);
        if (index < 0 || !accepts.test(current)) {
            throw new IllegalStateException(I18n.text("errors.current_volume_no_longer_exists"));
        }
        return new BookMap(index, volumes.size(), position -> {
            File volume = volumes.get(position);
            if (!volume.canRead() || !accepts.test(volume)) {
                return null;
            }
            return new ReadingTarget(volume.getPath(), null, root);
        });
    }

    static BookMap library(File current, List<LibraryChapter> chapters, Predicate<File> accepts) {
        int index = LibraryInspector.availableChapterIndex(chapters, FileUtils.normalizedPath(current));
        return new BookMap(index, chapters.size(), position -> {
            LibraryChapter chapter = chapters.get(position);
            File volume = LibraryInspector.availableFile(chapter.getSource());
            if (volume == null || !accepts.test(volume)) {
                return null;
            }
            return new ReadingTarget(volume.getPath(), chapter.getId(), null);
        });
    }

    ReadingTarget availableVolume(int index) {
        return candidate.apply(index);
    }
}
