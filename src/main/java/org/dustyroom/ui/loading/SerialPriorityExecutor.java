package org.dustyroom.ui.loading;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.RunnableFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public final class SerialPriorityExecutor implements ViewerTaskExecutor {
    // A spread needs at most two pending reads per decoder.
    private static final int SPREAD_PAGES = 2;

    private final ThreadPoolExecutor foreground = decoder("reader-page");
    private final ThreadPoolExecutor background = decoder("reader-prefetch");
    private final AtomicLong sequence = new AtomicLong();
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(
            1,
            1,
            0,
            TimeUnit.MILLISECONDS,
            new PriorityBlockingQueue<>(),
            runnable -> {
                Thread thread = new Thread(runnable, "manga-reader-image-loader");
                thread.setDaemon(true);
                return thread;
            }
    );

    private static ThreadPoolExecutor decoder(String name) {
        return new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(SPREAD_PAGES), Thread.ofPlatform().daemon().name(name).factory());
    }

    @Override
    public void decode(TaskPriority priority, RunnableFuture<?> read) {
        ThreadPoolExecutor worker = background;
        if (priority == TaskPriority.INTERACTIVE) {
            // A promoted task must not keep its completed raster in the prefetch queue.
            background.remove(read);
            worker = foreground;
        }
        worker.purge();
        worker.execute(read);
    }

    @Override
    public void finishDecoding() {
        foreground.close();
        background.close();
    }

    @Override
    public boolean execute(TaskPriority priority, Runnable task) {
        try {
            executor.execute(new PrioritizedTask(priority, sequence.getAndIncrement(), task));
            return true;
        } catch (RejectedExecutionException ignored) {
            return false;
        }
    }

    @Override
    public void close() {
        executor.shutdown();
    }

}
