package org.dustyroom.ui.loading;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.RecentHistory;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.ui.navigation.BookProbe;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Filesystem checks and decoding belong on a worker, never on Swing's EDT. */
@RequiredArgsConstructor
final class RecentBookLoader {
    private static final int HISTORY_LIMIT = 1000;
    private final ReaderStore store;
    private final Consumer<RuntimeException> coverFailure;
    // The serial worker keeps the current cards and at most one opening until the next refresh.
    private final Map<String, BufferedImage> covers = new HashMap<>();
    private Map.Entry<String, BufferedImage> opening;

    RecentBookLoader(ReaderStore store) {
        this(store, failure -> {
            throw failure;
        });
    }

    void rememberCover(String id, BufferedImage image) {
        opening = Map.entry(id, image);
    }

    List<RecentBook> load(boolean grouped) {
        RecentHistory history = store.recentBooks(grouped ? HISTORY_LIMIT : RecentGroups.MAX_CARDS);
        List<List<BookState>> groups = RecentGroups.select(history, grouped);
        Map<ReadingTarget, ChapterOwner> labels = RecentGroups.labels(history, groups, grouped);
        Set<String> shared = sharedDirectPaths(groups);
        List<RecentBook> cards = groups
                .stream()
                .map(chapters -> inspectGroup(chapters, labels, shared))
                .toList();
        clear();
        for (RecentBook card : cards) {
            if (card.getCover() != null) {
                covers.put(card.getThumbnailId(), card.getCover());
            }
        }
        return cards;
    }

    /** File and Folder readings can have the same title and the same source label. */
    private static Set<String> sharedDirectPaths(List<List<BookState>> groups) {
        Set<String> seen = new HashSet<>();
        Set<String> shared = new HashSet<>();
        for (List<BookState> group : groups) {
            for (BookState state : group) {
                ReadingTarget target = state.getTarget();
                if (target.getChapterId() == null && !seen.add(target.getSourceId())) {
                    shared.add(target.getSourceId());
                }
            }
        }
        return shared;
    }

    private RecentBook inspectGroup(List<BookState> chapters, Map<ReadingTarget, ChapterOwner> owners,
                                    Set<String> sharedPaths) {
        Map<ReadingTarget, ChapterOwner> labels = new HashMap<>();
        for (BookState chapter : chapters) {
            ReadingTarget target = chapter.getTarget();
            ChapterOwner owner = owners.get(target);
            if (owner != null) {
                labels.put(target, owner);
            }
        }
        BookSelection latest = BookSelection.from(chapters.getFirst(), labels);
        ReadingTarget target = latest.getTarget();
        boolean shared = chapters.size() == 1 && target.getChapterId() == null && sharedPaths.contains(target.getSourceId());
        boolean available = BookProbe.isAvailable(latest, store);
        String id = null;
        try {
            id = store.recentCoverId(target);
        } catch (RuntimeException failure) {
            coverFailure.accept(failure);
        }
        BufferedImage image = opening != null && opening.getKey().equals(id) ? opening.getValue() : covers.get(id);
        return RecentBook.forRefresh(chapters, labels, shared, available, id, image);
    }

    RecentBook cover(RecentBook book) {
        if (!book.isCoverPending()) {
            return book;
        }
        BookSelection latest = book.getSelection();
        String id = book.getThumbnailId();
        BufferedImage image;
        boolean available;
        try {
            image = store.recentCover(latest.getTarget(), id);
            available = book.isAvailable() && BookProbe.isAvailable(latest, store);
        } catch (RuntimeException failure) {
            coverFailure.accept(failure);
            return book.withCover(null, book.isAvailable());
        }
        if (image != null) {
            covers.put(id, image);
        }
        return book.withCover(image, available);
    }

    void clear() {
        opening = null;
        covers.clear();
    }
}
