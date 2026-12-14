package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.SessionFixture;
import org.junit.jupiter.api.Test;

class AsyncViewerSessionTest extends SessionFixture {
    @Test
    void rapidNavigationRunsFifoButPublishesOnlyTheLatestFrame() {
        prepare("trilogy");
        openBook();
        reader.next();
        reader.next();

        runInteractive();
        runInteractive();
        runInteractive();
        expectFrames(1);
        expectTitle("latest");
        expectLoads(1, 1);
        expectLoads(2, 0);
        expectLoads(3, 1);

        runPrefetch();
    }

    @Test
    void queuedUiCallbacksFromAnOlderRequestAreIgnored() {
        deferCallbacks();
        prepare("pair");
        openBook();
        runInteractive();
        reader.next();

        deliverCallbacks();
        expectFrames(0);

        runInteractive();
        deliverCallbacks();
        expectFrames(1);
        expectTitle("pairSecond");
    }
}
