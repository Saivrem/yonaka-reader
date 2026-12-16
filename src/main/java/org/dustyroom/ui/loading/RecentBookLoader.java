package org.dustyroom.ui.loading;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.persistence.ReaderStore;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Filesystem checks and decoding belong on a worker, never on Swing's EDT.
 */
@RequiredArgsConstructor
final class RecentBookLoader {
    private static final int HISTORY_LIMIT = 1000;
    private final ReaderStore store;

    List<RecentBook> load(boolean grouped) {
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

    private RecentBook inspectGroup(List<BookState> chapters, Map<String, ChapterOwner> owners) {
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

    private boolean isAvailable(BookState state) {
        Optional<LibrarySource> source = store.librarySource(state.getSourceId());
        if (source.isPresent()) {
            return LibraryInspector.isAvailable(source.get());
        }
        try {
            Path path = Path.of(state.getSourceId());
            return Files.isReadable(path) && (Files.isDirectory(path) || Files.isRegularFile(path));
        } catch (RuntimeException exception) {
            return false;
        }
    }

    RecentBook cover(RecentBook book) {
        if (!book.isAvailable()) {
            return book;
        }
        // Cover tasks run later and the path may now point to a different kind of source or a symlink.
        boolean available = isAvailable(book.getState());
        BufferedImage image = available ? BookCoverLoader.load(book.getState().getSourceId()) : null;
        if (available && image == null) {
            available = isAvailable(book.getState());
        }
        return new RecentBook(book.getState(), available, image, book.getChapters(), book.getOwners());
    }
}
