package org.dustyroom.ui.navigation;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.direction.Direction;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.utils.FileUtils;

import java.io.File;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

/** A snapshot of volume order for one move. Availability is checked only at visited positions. */
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class BookMap {
    @Getter
    private final int currentIndex;
    @Getter
    private final int size;
    private final BiFunction<Integer, Direction, ReadingTarget> candidate;

    static BookMap local(File current, List<File> volumes, ReadingTarget target, String root,
                         Predicate<File> accepts, Function<File, List<String>> chapters) {
        int index = FileUtils.indexOfFile(volumes, current);
        if (index < 0 || !accepts.test(current)) {
            throw new IllegalStateException(I18n.text("errors.current_volume_no_longer_exists"));
        }

        // Only expand the current file. Other containers each occupy one slot until we enter them.
        String entry = SourceAddress.entry(target.getSourceId());
        List<String> entries = entry == null ? List.of() : chapters.apply(current);
        int offset = entry == null ? 0 : entries.indexOf(entry);
        if (offset < 0) {
            throw new IllegalStateException(I18n.text("errors.current_volume_no_longer_exists"));
        }
        int extra = Math.max(0, entries.size() - 1);
        return new BookMap(index + offset, volumes.size() + extra, (position, direction) -> {
            if (position >= index && position < index + entries.size()) {
                return target.withSourceId(SourceAddress.key(current.getPath(), entries.get(position - index)));
            }

            File volume = volumes.get(position > index ? position - extra : position);
            if (!volume.canRead() || !accepts.test(volume)) {
                return null;
            }
            List<String> adjacent = chapters.apply(volume);
            if (adjacent.isEmpty()) {
                return new ReadingTarget(volume.getPath(), null, root);
            }
            String entryName = direction == Direction.NEXT ? adjacent.getFirst() : adjacent.getLast();
            String key = SourceAddress.key(volume.getPath(), entryName);
            return new ReadingTarget(key, null, root == null ? volume.getPath() : root);
        });
    }

    static BookMap library(ReadingTarget current, List<LibraryChapter> chapters, Predicate<File> accepts) {
        int index = LibraryInspector.availableChapterIndex(chapters, current);
        return new BookMap(index, chapters.size(), (position, _) -> {
            LibraryChapter chapter = chapters.get(position);
            File volume = LibraryInspector.availableFile(chapter.getSource());
            if (volume == null || !accepts.test(volume)) {
                return null;
            }
            return chapter.getTarget();
        });
    }

    ReadingTarget availableVolume(int index, Direction direction) {
        return candidate.apply(index, direction);
    }
}
