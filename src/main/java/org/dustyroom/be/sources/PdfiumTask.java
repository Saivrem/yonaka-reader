package org.dustyroom.be.sources;

import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

/** Reading and prefetch precede queued covers and thumbnails. Preserve FIFO within each group. */
final class PdfiumTask<T> extends FutureTask<T> implements Comparable<PdfiumTask<?>> {
    private final boolean preview;
    private final long sequence;

    PdfiumTask(boolean preview, long sequence, Callable<T> action) {
        super(action);
        this.preview = preview;
        this.sequence = sequence;
    }

    @Override
    public int compareTo(PdfiumTask<?> other) {
        int priority = Boolean.compare(preview, other.preview);
        return priority == 0 ? Long.compare(sequence, other.sequence) : priority;
    }

    /** Let the native owner finish cleanup even when the waiting Java thread is interrupted. */
    T await() throws IOException {
        boolean interrupted = false;
        try {
            while (true) {
                try {
                    return get();
                } catch (InterruptedException e) {
                    interrupted = true;
                } catch (ExecutionException e) {
                    switch (e.getCause()) {
                        case RuntimeException failure -> throw failure;
                        case Error failure -> throw failure;
                        case IOException failure -> throw failure;
                        default -> throw new IOException(e.getCause());
                    }
                }
            }
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
