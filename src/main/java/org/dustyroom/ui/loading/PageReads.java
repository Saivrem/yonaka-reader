package org.dustyroom.ui.loading;

import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.sources.PageSource;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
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

    /** Keep a panel prefetch behind the selected page, never an obsolete turn ahead of it. */
    void select(PageSource source, int index, boolean paired) {
        if (pending.isEmpty()) {
            return;
        }
        boolean serial = source.isRenderingSerialized();
        List<PageRef> pages = source.getPages();
        PageKey first = pages.get(index).getKey();
        boolean keepAdjacent = paired || serial && (cache.contains(first) || pending.containsKey(first));
        PageKey second = keepAdjacent && index + 1 < pages.size() ? pages.get(index + 1).getKey() : null;

        pending.entrySet().removeIf(entry -> {
            PageKey key = entry.getKey();
            PageRead read = entry.getValue();
            if (key.equals(first) || key.equals(second) && (paired || !read.isInteractive())) {
                return false;
            }
            // Independent decoders can finish an already started read without delaying a reversal.
            return (serial || !read.isStarted()) && read.cancel(false);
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

    CompletableFuture<BufferedImage> inFlight(PageRef page) {
        PageRead read = pending.get(page.getKey());
        return read == null ? null : read.getResult();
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
