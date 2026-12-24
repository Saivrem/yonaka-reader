package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.ExecutorFixture;
import org.junit.jupiter.api.Test;

import static org.dustyroom.ui.loading.TaskPriority.INTERACTIVE;
import static org.dustyroom.ui.loading.TaskPriority.PREFETCH;

class SerialPriorityExecutorTest extends ExecutorFixture {
    @Test
    void queuedInteractiveWorkRunsBeforePrefetch() throws InterruptedException {
        pauseWorker();
        enqueue(PREFETCH);
        enqueue(INTERACTIVE);
        resumeWorker();

        expectInteractiveFirst();
    }

    @Test
    void promotedReadsFreeTheirSlotsWhileTheBackgroundWorkerIsBusy() throws Exception {
        blockBackgroundDecode();

        promoteQueuedReads();

        expectAnotherPrefetch();
    }

    @Test
    void submissionAfterCloseIsRejectedWithoutThrowing() throws InterruptedException {
        closeExecutor();
        expectSubmissionRejected();
    }
}
