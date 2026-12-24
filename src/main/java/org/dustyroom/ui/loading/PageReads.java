package org.dustyroom.ui.loading;

import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.sources.PageSource;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.dustyroom.ui.loading.TaskPriority.INTERACTIVE;
import static org.dustyroom.ui.loading.TaskPriority.PREFETCH;

/** The command worker owns the pending reads. Only independent page decodes run off that worker. */
final class PageReads {
    private final ViewerTaskExecutor tasks;
    private final BoundedImageCache cache;
    private final Map<PageKey, PageRead> pending = new HashMap<>();

    PageReads(ViewerTaskExecutor tasks, BoundedImageCache cache) {
        this.tasks = tasks;
        this.cache = cache;
    }

    void cancelAll() {
        pending.values().forEach(read -> read.cancel(false));
        pending.clear();
    }

    /** Keep running reads reusable across a reversal. Drop obsolete work still waiting in either queue. */
    void select(PageRef first, PageRef second) {
        pending.entrySet().removeIf(entry -> {
            PageKey key = entry.getKey();
            if (key.equals(first.getKey()) || second != null && key.equals(second.getKey())) {
                return false;
            }
            PageRead read = entry.getValue();
            return !read.isStarted() && read.cancel(false);
        });
    }

    CompletableFuture<BufferedImage> load(PageSource source, PageRef page, boolean opening) {
        if (page == null) {
            return CompletableFuture.completedFuture(null);
        }
        if (!opening) {
            BufferedImage cached = cache.get(page.getKey());
            if (cached != null) {
                return CompletableFuture.completedFuture(cached);
            }
        }
        PageRead read = pending.get(page.getKey());
        if (read == null) {
            read = start(source, page, INTERACTIVE);
        } else {
            read.promote(tasks);
        }
        return read.getResult();
    }

    void prefetch(PageSource source, PageRef page) {
        PageKey key = page.getKey();
        if (cache.contains(key) || pending.containsKey(key)) {
            return;
        }
        try {
            start(source, page, PREFETCH);
        } catch (RuntimeException ignored) {
            // An explicit turn will report any failure to read this page.
        }
    }

    private PageRead start(PageSource source, PageRef page, TaskPriority priority) {
        PageKey key = page.getKey();
        CompletableFuture<BufferedImage> result = new CompletableFuture<>();
        PageRead read = new PageRead(source.detachedLoad(page, result::isCancelled), result);
        read.schedule(tasks, priority);
        pending.put(key, read);
        Runnable complete = () -> {
            if (pending.remove(key, read) && priority == PREFETCH && !result.isCompletedExceptionally()) {
                cache.put(key, read.resultNow());
            }
        };
        if (result.isDone()) {
            complete.run();
        } else {
            result.whenComplete((_, _) -> tasks.execute(INTERACTIVE, complete));
        }
        return read;
    }
}
