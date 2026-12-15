package org.dustyroom.support.storage;

import org.dustyroom.ui.loading.TaskPriority;
import org.dustyroom.ui.loading.ViewerTaskExecutor;

final class DirectViewerExecutor implements ViewerTaskExecutor {
    @Override
    public boolean execute(TaskPriority priority, Runnable task) {
        task.run();
        return true;
    }

    @Override
    public void close() {
    }
}
