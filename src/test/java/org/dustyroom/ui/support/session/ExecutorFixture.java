package org.dustyroom.ui.support.session;

import org.dustyroom.ui.loading.SerialPriorityExecutor;
import org.dustyroom.ui.loading.TaskPriority;
import org.junit.jupiter.api.AfterEach;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class ExecutorFixture {
    private final SerialPriorityExecutor executor = new SerialPriorityExecutor();
    private final TaskGate blocker = new TaskGate();
    private final CountDownLatch completed = new CountDownLatch(2);
    private final List<TaskPriority> sequence = new CopyOnWriteArrayList<>();
    private volatile Thread worker;

    protected void pauseWorker() throws InterruptedException {
        assertTrue(executor.execute(TaskPriority.INTERACTIVE, () -> {
            worker = Thread.currentThread();
            blocker.block();
        }));
        blocker.awaitEntry();
    }

    protected void enqueue(TaskPriority priority) {
        assertTrue(executor.execute(priority, () -> {
            sequence.add(priority);
            completed.countDown();
        }));
    }

    protected void resumeWorker() throws InterruptedException {
        blocker.release();
        assertTrue(completed.await(5, TimeUnit.SECONDS), "Queued work did not finish");
    }

    protected void expectInteractiveFirst() {
        assertEquals(List.of(json("/session/priority.json", TaskPriority[].class)), sequence);
    }

    protected void blockBackgroundDecode() throws InterruptedException {
        executor.decode(TaskPriority.PREFETCH, new FutureTask<>(blocker::block, null));
        blocker.awaitEntry();
    }

    protected void promoteQueuedReads() throws Exception {
        for (int index = 0; index < 8; index++) {
            FutureTask<Boolean> read = new FutureTask<>(() -> true);
            executor.decode(TaskPriority.PREFETCH, read);
            executor.decode(TaskPriority.INTERACTIVE, read);
            assertTrue(read.get(5, TimeUnit.SECONDS));
        }
    }

    protected void expectAnotherPrefetch() throws Exception {
        FutureTask<Boolean> next = new FutureTask<>(() -> true);
        executor.decode(TaskPriority.PREFETCH, next);
        blocker.assertBlocked();
        blocker.release();
        assertTrue(next.get(5, TimeUnit.SECONDS));
    }

    protected void expectSubmissionRejected() {
        assertFalse(executor.execute(TaskPriority.PREFETCH, () -> sequence.add(TaskPriority.PREFETCH)));
        assertEquals(List.of(), sequence);
    }

    @AfterEach
    protected final void closeExecutor() throws InterruptedException {
        blocker.release();
        executor.finishDecoding();
        executor.close();
        if (worker != null) {
            assertTrue(worker.join(Duration.ofSeconds(5)), "Executor did not stop");
        }
        blocker.assertCompleted();
    }
}
