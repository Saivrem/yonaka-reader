package org.dustyroom.ui.loading;

import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.sources.PageSource;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import static org.dustyroom.ui.loading.TaskPriority.INTERACTIVE;
import static org.dustyroom.ui.loading.TaskPriority.PREFETCH;

/** Owned by the command worker. Only detached reads cross into the decoder threads. */
final class PageWindow {
    static final int MAX_PAGES = 3 * 2;

    private final ViewerTaskExecutor tasks;
    private final BoundedImageCache cache;
    private final Map<PageKey, PageRead> pending = new HashMap<>();
    private boolean opening;

    PageWindow(ViewerTaskExecutor tasks, BoundedImageCache cache) {
        this.tasks = tasks;
        this.cache = cache;
    }

    void beginOpen() {
        discardExcept(Set.of());
        opening = true;
    }

    void discardOpening() {
        if (opening) {
            discardExcept(Set.of());
            opening = false;
        }
    }

    void show(SpreadLoad spread) {
        if (opening) {
            cache.clear();
            opening = false;
        }
        spread.cacheIn(cache);
    }

    void clear() {
        opening = false;
        discardExcept(Set.of());
        cache.clear();
    }

    void select(PageRef first, PageRef second) {
        Set<PageKey> selected = second == null ? Set.of(first.getKey()) : Set.of(first.getKey(), second.getKey());
        pending.entrySet().removeIf(entry -> {
            if (!selected.contains(entry.getKey()) && !entry.getValue().isStarted() && entry.getValue().isInteractive()) {
                entry.getValue().cancel(false);
                return true;
            }
            return false;
        });
    }

    CompletableFuture<BufferedImage> load(PageSource source, PageRef page) {
        if (page == null) {
            return CompletableFuture.completedFuture(null);
        }
        PageKey key = page.getKey();
        BufferedImage image = opening ? null : cache.get(key);
        if (image != null) {
            return CompletableFuture.completedFuture(image);
        }
        PageRead read = pending.get(key);
        if (read == null) {
            read = start(source, page, INTERACTIVE);
        } else {
            read.promote(tasks);
        }
        return read.getResult();
    }

    private PageRead start(PageSource source, PageRef page, TaskPriority priority) {
        PageKey key = page.getKey();
        CompletableFuture<BufferedImage> result = new CompletableFuture<>();
        PageRead read = new PageRead(source.detachedLoad(page, result::isCancelled), result);
        pending.put(key, read);
        try {
            read.schedule(tasks, priority);
        } catch (RuntimeException error) {
            pending.remove(key);
            throw error;
        }
        Runnable complete = () -> {
            if (pending.remove(key, read) && !opening && !result.isCompletedExceptionally()) {
                cache.prefetch(key, read.resultNow());
            }
        };
        if (result.isDone()) {
            complete.run();
        } else {
            result.whenComplete((_, _) -> tasks.execute(INTERACTIVE, complete));
        }
        return read;
    }

    void prefetch(PageSource source, Set<PageRef> pages, PageRef first, PageRef second) {
        Set<PageKey> keys = pages
                .stream()
                .map(PageRef::getKey)
                .collect(Collectors.toSet());
        discardExcept(keys);
        cache.retain(keys);
        for (PageRef page : pages) {
            PageKey key = page.getKey();
            if (page.equals(first) || page.equals(second) || cache.contains(key) || pending.containsKey(key)) {
                continue;
            }
            try {
                start(source, page, PREFETCH);
            } catch (RuntimeException ignored) {
                // A future explicit request reports an unreadable neighbor.
            }
        }
    }

    private void discardExcept(Set<PageKey> keys) {
        pending.entrySet().removeIf(entry -> {
            if (keys.contains(entry.getKey())) {
                return false;
            }
            entry.getValue().cancel(false);
            return true;
        });
    }
}
