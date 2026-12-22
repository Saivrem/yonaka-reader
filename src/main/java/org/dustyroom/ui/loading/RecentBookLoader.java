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

/** Filesystem checks and decoding belong on a worker, never on Swing's EDT. */
@RequiredArgsConstructor
final class RecentBookLoader {
    private static final int HISTORY_LIMIT = 1000;
    private final ReaderStore store;

    List<RecentBook> load(boolean grouped) {
        RecentHistory history = store.recentBooks(grouped ? HISTORY_LIMIT : RecentGroups.MAX_CARDS);
        List<List<BookState>> groups = RecentGroups.select(history, grouped);
        Map<ReadingTarget, ChapterOwner> labels = RecentGroups.labels(history, groups, grouped);
        Set<ReadingTarget> split = grouped ? splitFolders(groups, labels) : Set.of();
        Set<String> direct = new HashSet<>();
        Set<String> folders = new HashSet<>();
        for (List<BookState> group : groups) {
            for (BookState state : group) {
                ReadingTarget target = state.getTarget();
                if (target.getChapterId() == null) {
                    direct.add(target.getSourceId());
                    if (target.getOpeningRoot() != null) {
                        folders.add(target.getSourceId());
                    }
                }
            }
        }
        return groups
                .stream()
                .map(chapters -> inspectGroup(chapters, labels, direct, folders, split))
                .toList();
    }

    /** Only visible cards need a label distinguishing two groups in the same folder. */
    private static Set<ReadingTarget> splitFolders(List<List<BookState>> groups, Map<ReadingTarget, ChapterOwner> owners) {
        Map<String, ReadingTarget> firstByFolder = new HashMap<>();
        Set<ReadingTarget> split = new HashSet<>();
        for (List<BookState> group : groups) {
            BookState latest = group.getFirst();
            ReadingTarget target = latest.getTarget();
            String folder = RecentBook.folderOf(latest, owners.get(target));
            ReadingTarget first = firstByFolder.putIfAbsent(folder, target);
            if (first != null) {
                split.add(first);
                split.add(target);
            }
        }
        return split;
    }

    private RecentBook inspectGroup(List<BookState> chapters, Map<ReadingTarget, ChapterOwner> owners,
                                    Set<String> direct, Set<String> folders, Set<ReadingTarget> split) {
        Map<ReadingTarget, ChapterOwner> labels = new HashMap<>();
        boolean shared = false;
        for (BookState chapter : chapters) {
            ReadingTarget target = chapter.getTarget();
            ChapterOwner owner = owners.get(target);
            if (owner != null) {
                labels.put(target, owner);
            }
            if (target.getChapterId() != null) {
                shared |= direct.contains(target.getSourceId());
            } else if (target.getOpeningRoot() == null) {
                shared |= folders.contains(target.getSourceId());
            }
        }
        BookSelection latest = BookSelection.from(chapters.getFirst(), labels);
        boolean available = BookProbe.isAvailable(latest, store);
        return new RecentBook(chapters, labels, shared, split.contains(latest.getTarget()), available, null);
    }

    RecentBook cover(RecentBook book) {
        BookSelection latest = book.getSelection();
        BufferedImage image = store.recentCover(latest.getTarget());
        boolean available = book.isAvailable() && BookProbe.isAvailable(latest, store);
        return new RecentBook(book.getChapters(), book.getOwners(), book.isSharedPath(), book.isSplitFolder(), available, image);
    }
}
