package org.dustyroom.ui.loading;

import lombok.Getter;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.book.Picture;

import java.awt.image.BufferedImage;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.FutureTask;
import java.util.function.Supplier;

/** One detached decode. Submitting the same task at foreground priority cannot run it twice. */
final class PageRead extends FutureTask<BufferedImage> {
    @Getter
    private final CompletableFuture<BufferedImage> result;
    @Getter
    private boolean interactive;
    @Getter
    private volatile boolean started;

    PageRead(Supplier<Picture> load, CompletableFuture<BufferedImage> result) {
        super(() -> {
            Picture picture = load.get();
            if (picture == null || picture.getImage() == null) {
                throw new IllegalStateException(I18n.text("ui.image_source_returned_an_empty_page"));
            }
            return picture.getImage();
        });
        this.result = result;
    }

    void schedule(ViewerTaskExecutor tasks, TaskPriority priority) {
        interactive = priority == TaskPriority.INTERACTIVE;
        tasks.decode(priority, this);
    }

    void promote(ViewerTaskExecutor tasks) {
        if (!interactive && !started && !isDone()) {
            schedule(tasks, TaskPriority.INTERACTIVE);
        }
    }

    @Override
    public void run() {
        started = true;
        super.run();
    }

    @Override
    protected void done() {
        switch (state()) {
            case SUCCESS -> result.complete(resultNow());
            case FAILED -> result.completeExceptionally(exceptionNow());
            case CANCELLED -> result.cancel(false);
            default -> throw new IllegalStateException();
        }
    }
}
