package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.CloseFixture;
import org.junit.jupiter.api.Test;

class AsyncViewerSessionConcurrencyTest extends CloseFixture {
    @Test
    void unloadDuringDecodeSuppressesTheResultAndClosesTheCandidate() throws InterruptedException {
        prepareBlockedDecode();

        unloadDuringDecode();
        releaseDecode();
        expectDiscardedDecode();
    }

    @Test
    void closeWaitsForInFlightDecodeAndSuppressesItsCallback() throws InterruptedException {
        prepareBlockedDecode();

        requestCloseDuringDecode();
        releaseDecode();
        expectDiscardedDecode();
    }
}
