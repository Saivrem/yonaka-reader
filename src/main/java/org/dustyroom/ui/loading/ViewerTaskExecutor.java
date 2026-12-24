package org.dustyroom.ui.loading;

import java.util.concurrent.RunnableFuture;

public interface ViewerTaskExecutor extends AutoCloseable {
    boolean execute(TaskPriority priority, Runnable task);

    /** Run a read that owns its resources. A synchronous executor can finish it inline. */
    default void decode(TaskPriority priority, RunnableFuture<?> read) {
        read.run();
    }

    default void finishDecoding() {
    }

    @Override
    void close();
}
