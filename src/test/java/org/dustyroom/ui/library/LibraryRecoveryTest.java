package org.dustyroom.ui.library;

import org.dustyroom.ui.support.session.LibraryRecoveryFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;

class LibraryRecoveryTest extends LibraryRecoveryFixture {
    @Test
    void stoppingBeforeRollbackStillClosesTheProfile() {
        beginReset();

        closeReader();

        expectClosedProfile();
    }

    @ParameterizedTest(name = "Reset interrupts a {0} reply")
    @ValueSource(strings = {"shelf", "cover", "recent", "bookmarks"})
    void rollbackRestartsTheShelfAndAcceptsNewCoverRequests(String request) throws IOException {
        holdReply(request, controller::cover);

        resetBeforeDelivery();

        expectRestoredShelf(id -> controller.panel().work(id));
        expectFreshCover(controller::cover);
    }
}
