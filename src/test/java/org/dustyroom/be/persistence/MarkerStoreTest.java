package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.MarkerFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.sql.SQLException;

import static org.dustyroom.support.storage.CommitCleanupConnection.failAfterCommit;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class MarkerStoreTest extends MarkerFixture {
    @Test
    void directOpeningKeepsAMarkerWhenTheShelfEntryIsRemoved() throws IOException, SQLException {
        shareDocument();

        removeShelf();
        assertKnownMarker();
        forgetDocument();

        assertMarkersGone();
    }

    @ParameterizedTest(name = "keep shelf marker after removing Recent via {0}")
    @MethodSource("folderSpellings")
    void removingBothRecentEntriesLeavesTheShelfMarkerUntilTheBookIsDeleted(String spelling) throws IOException, SQLException {
        useDirectSpelling(spelling);
        shareDocument();

        forgetDocument();
        hideChapter();
        assertKnownMarker();
        removeShelf();

        assertMarkersGone();
    }

    @Test
    void forgettingTheDocumentDoesNotReleaseItsExplicitlyOpenedParent() throws IOException {
        openDirect();
        openFolder();

        forgetDocument();
        assertOnlyFolderMarked();
        forgetFolder();

        assertMarkersGone();
    }

    @Test
    void forgettingAMissingDocumentReleasesItsRemainingSidecar() throws IOException {
        writeKnownMarker();
        openDirect();
        removeDocumentOnly();

        forgetDocument();

        assertMissingDocumentReleased();
    }

    @Test
    void aDirectReadOfACopyRetainsItsNewMarkerAfterShelfRemoval() throws IOException, SQLException {
        readCopiedDocument();

        confirmCopyAndRemoveShelfEntry();

        assertNewDirectIdentity();
        forgetDocument();
        assertMarkersGone();
    }

    @ParameterizedTest(name = "failure during {0}")
    @ValueSource(strings = {"update", "commit"})
    void aFailedCopyAssignmentLeavesTheMarkerAndProgressReadyForRetry(String phase) throws IOException, SQLException {
        readCopiedDocument();

        failCopyAssignment(phase);
        assertOriginalCopyIdentity();
        confirmCopyAndRemoveShelfEntry();

        assertNewDirectIdentity();
    }

    @Test
    void aCommittedCopyKeepsItsNewMarkerWhenRestoringAutoCommitFails() throws IOException, SQLException {
        readCopiedDocument();

        failAfterCommit(database, connection -> new MarkerStore(connection).assignCopy(file, originalMarkerId()));

        reopen();
        assertNewDirectIdentity();
    }

    @Test
    void aRenewedMarkerSurvivesFailureAfterCommit() throws IOException, SQLException {
        writeKnownMarker();
        openDirect();
        loseMarker();

        failAfterCommit(database, connection -> new MarkerStore(connection).attach(direct.getTarget()));

        reopen();
        assertNewDirectIdentity();
    }

    @Test
    void deletingAnOfflineEntryLeavesItsFilesAlone() throws IOException {
        writeKnownMarker();
        openDirect();
        disconnect();

        forgetDocument();

        assertDisconnectedUntouched();
    }

    @Test
    @EnabledOnOs({OS.MAC, OS.LINUX})
    void readOnlyDocumentsCanStillSaveProgress() throws IOException {
        openReadOnlyFolder();
    }

    @Test
    void reopeningAfterMarkerLossIssuesAFreshIdentity() throws IOException, SQLException {
        writeKnownMarker();
        openDirect();
        loseMarker();

        openDirect();

        assertNewDirectIdentity();
    }

    @ParameterizedTest(name = "respect missing shelf marker when reading via {0}")
    @MethodSource("folderSpellings")
    void directReadingCannotReplaceAMissingShelfMarker(String spelling) throws IOException {
        useDirectSpelling(spelling);
        writeKnownMarker();
        importAndRead();
        openDirect();
        loseMarker();

        resumeWithoutWritableMarker();

        assertMarkersGone();
    }

    @Test
    void replacingADocumentAlsoClearsItsPreviousFilesystemSpelling() throws IOException {
        useDirectSpelling(alternateSpelling());
        writeKnownMarker();
        openDirect();

        replaceViaOriginalSpelling();
        forgetDocument();

        assertMarkersGone();
    }

    @Test
    void aPendingRepairRetainsTheMovedMarkerUntilShelfRemoval() throws IOException, SQLException {
        shareRepairLocation();

        forgetDocument();
        assertRepairMarkerRetained();
        removeShelf();

        assertRepairMarkerReleased();
    }

    @Test
    void aFailedShelfDeletionKeepsItsMarker() throws IOException, SQLException {
        writeKnownMarker();
        importAndRead();
        rejectShelfDeletion();

        assertThrowsExactly(IllegalStateException.class, this::removeShelf);

        assertKnownMarker();
    }

    @Test
    void resetReleasesAllOwnedMarkersAndPreservesBooks() throws IOException, SQLException {
        shareDocument();
        openFolder();

        store().reset();

        assertMarkersGone();
    }
}
