package org.dustyroom.ui.loading;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.persistence.ReaderStore;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Filesystem checks and decoding belong on a worker, never on Swing's EDT.
 */
@UtilityClass
class RecentBookLoader {
    private static final int HISTORY_LIMIT = 1000;

    static List<RecentBook> load(ReaderStore store, boolean grouped) {
        List<BookState> history = store.recentBooks(HISTORY_LIMIT);
        if (history.isEmpty()) {
            return List.of();
        }
        Map<String, ChapterOwner> owners = grouped ? store.recentOwners(HISTORY_LIMIT) : Map.of();
        return RecentGroups.select(history, grouped, owners)
                           .stream()
                           .map(chapters -> inspectGroup(chapters, owners))
                           .toList();
    }

    private static RecentBook inspectGroup(List<BookState> chapters, Map<String, ChapterOwner> owners) {
        BookState latest = chapters.getFirst();
        if (!owners.containsKey(latest.getSourceId())) {
            return new RecentBook(latest, isAvailable(latest), null, chapters);
        }

        Map<String, ChapterOwner> labels = chapters
                .stream()
                .map(BookState::getSourceId)
                .collect(Collectors.toUnmodifiableMap(Function.identity(), owners::get));
        return new RecentBook(latest, isAvailable(latest), null, chapters, labels);
    }

    static RecentBook inspect(BookState state) {
        return inspectGroup(List.of(state), Map.of());
    }

    private static boolean isAvailable(BookState state) {
        try {
            Path path = Path.of(state.getSourceId());
            return Files.isReadable(path) && (Files.isDirectory(path) || Files.isRegularFile(path));
        } catch (RuntimeException exception) {
            return false;
        }
    }

    static RecentBook cover(RecentBook book) {
        if (!book.isAvailable()) {
            return book;
        }
        BufferedImage image = BookCoverLoader.load(book.getState().getSourceId());
        boolean available = image != null || isAvailable(book.getState());
        return new RecentBook(book.getState(), available, image, book.getChapters(), book.getOwners());
    }
}
