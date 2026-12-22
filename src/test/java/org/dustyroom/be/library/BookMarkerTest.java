package org.dustyroom.be.library;

import org.dustyroom.support.storage.MarkerFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;

class BookMarkerTest extends MarkerFixture {
    @Test
    void folderAndDocumentEachGetOneStableHiddenIdentity() throws IOException {
        assertSeparateMarkers();
    }

    @ParameterizedTest(name = "foreign content {index}: {0}")
    @MethodSource("foreignContents")
    void foreignFilesAreNeverReplacedOrDeleted(String content) throws IOException {
        rejectConflictingFile(content);
    }

    @Test
    void aConfirmedCopyGetsANewIdentityAndRejectsStaleRemoval() throws IOException {
        writeKnownMarker();

        replaceConfirmedCopy();
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void aLinkedMarkerIsNeverFollowed() throws IOException {
        rejectLinkedMarker();
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void aDocumentReplacedByALinkCannotUseTheOriginalSidecar() throws IOException {
        writeKnownMarker();

        replaceDocumentWithLink();

        expectSidecarIgnored();
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void aLinkedParentCannotRedirectMarkerWrites() throws IOException {
        rejectLinkedFolder();
    }
}
