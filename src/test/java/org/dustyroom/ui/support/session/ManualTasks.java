package org.dustyroom.ui.support.session;

import org.dustyroom.ui.loading.TaskPriority;
import org.dustyroom.ui.loading.ViewerTaskExecutor;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.TreeMap;

final class ManualTasks implements ViewerTaskExecutor {
    private final TreeMap<TaskPriority, Queue<Runnable>> pending = new TreeMap<>();
    private boolean closed;

    @Override
    public boolean execute(TaskPriority priority, Runnable task) {
        if (closed) {
            return false;
        }
        pending.computeIfAbsent(priority, _ -> new ArrayDeque<>()).add(task);
        return true;
    }

    TaskPriority runNext() {
        TaskPriority priority = pending.firstKey();
        Queue<Runnable> queue = pending.get(priority);
        Runnable task = queue.remove();
        if (queue.isEmpty()) {
            pending.remove(priority);
        }
        task.run();
        return priority;
    }

    void drain() {
        while (!pending.isEmpty()) {
            runNext();
        }
    }

    @Override
    public void close() {
        closed = true;
    }
}
