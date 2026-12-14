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

        runOpenAndTwoTurns();
        expectFrames(1);
        expectTitle("latest");
        expectDecodes("rapidTurn");

        runPrefetch();
    }

    @Test
    void queuedUiCallbacksFromAnOlderRequestAreIgnored() {
        deferCallbacks();
        prepare("pair");
        openAndDecode();
        reader.next();

        deliverCallbacks();
        expectFrames(0);

        runInteractive();
        deliverCallbacks();
        expectFrames(1);
        expectTitle("pairSecond");
    }
}
