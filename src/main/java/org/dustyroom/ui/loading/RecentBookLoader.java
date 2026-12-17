package org.dustyroom.ui.loading;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.ui.navigation.BookProbe;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Filesystem checks and decoding belong on a worker, never on Swing's EDT. */
@RequiredArgsConstructor
final class RecentBookLoader {
    private static final int HISTORY_LIMIT = 1000;
    private final ReaderStore store;

    List<RecentBook> load(boolean grouped) {
        List<BookState> history = store.recentBooks(HISTORY_LIMIT);
        if (history.isEmpty()) {
            return List.of();
        }

        Map<ReadingTarget, ChapterOwner> owners = store.recentOwners(HISTORY_LIMIT);
        List<List<BookState>> groups = RecentGroups.select(history, grouped, owners);
        Set<String> directPaths = groups
                .stream()
                .flatMap(List::stream)
                .filter(state -> state.getChapterId() == null)
                .map(BookState::getSourceId)
                .collect(Collectors.toSet());
        return groups
                .stream()
                .map(chapters -> inspectGroup(chapters, owners, directPaths))
                .toList();
    }

    private RecentBook inspectGroup(List<BookState> chapters, Map<ReadingTarget, ChapterOwner> owners,
                                    Set<String> directPaths) {
        Map<ReadingTarget, ChapterOwner> labels = new HashMap<>();
        boolean alsoDirect = false;
        for (BookState chapter : chapters) {
            ReadingTarget target = chapter.getTarget();
            ChapterOwner owner = owners.get(target);
            if (owner != null) {
                labels.put(target, owner);
            }
            if (target.getChapterId() != null && directPaths.contains(target.getSourceId())) {
                alsoDirect = true;
            }
        }
        BookState latest = chapters.getFirst();
        return new RecentBook(latest, BookProbe.isAvailable(latest.getTarget(), store), null, chapters, labels, alsoDirect);
    }

    RecentBook cover(RecentBook book) {
        BookState state = book.getState();
        ReadingTarget target = state.getTarget();
        ChapterOwner owner = book.getOwners().get(target);
        byte[] cover = owner == null || owner.getId() == null ? null : store.libraryCover(owner.getId());

        // A delayed task may find that the selected file or a parent directory has changed.
        boolean available = book.isAvailable() && BookProbe.isAvailable(target, store);
        BufferedImage image = BookCoverLoader.load(available ? target.getSourceId() : null, cover);
        if (available && image == null) {
            available = BookProbe.isAvailable(target, store);
        }
        return new RecentBook(state, available, image, book.getChapters(), book.getOwners(), book.isAlsoDirect());
    }
}
