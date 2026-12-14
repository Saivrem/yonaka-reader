package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.PreviewFixture;
import org.junit.jupiter.api.Test;

class SessionCleanupTest extends PreviewFixture {
    @Test
    void failedSetupReleasesTheOpeningWorkerAndClosesItsCandidate() {
        expectCleanupAfterFailure(this::prepareBlockedDecode);
    }

    @Test
    void failedScenarioReleasesTheThumbnailWorkerAndDrainsTheSessionQueue() {
        prepare("four");
        openBook();
        expectSpread("first");

        expectCleanupAfterFailure(() -> blockThumbnail(4));
        expectCompletedThumbnail();
    }
}
