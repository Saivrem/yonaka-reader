package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.CloseFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AsyncViewerSessionConcurrencyTest extends CloseFixture {
    @ParameterizedTest(name = "Unload while decoding page {0} of the opening frame")
    @ValueSource(ints = {1, 2})
    void unloadDuringDecodeSuppressesTheResultAndClosesTheCandidate(int page) throws InterruptedException {
        prepareBlockedDecode(page);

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
