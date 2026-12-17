package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.LibraryLocationFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.sql.SQLException;

class LibraryLocationTest extends LibraryLocationFixture {
    @ParameterizedTest(name = "Move {0}")
    @CsvFileSource(resources = "/storage/targets/location-types.csv")
    void movingABookWithItsMarkerRebindsPagesAndBookmarks(String scenario, boolean archive)
            throws IOException, SQLException {
        readBook(archive);

        moveBookWithMarker();
        rejectDelayedShelfWrites();
        reopen();

        expectMovedBook();
    }

    @Test
    void renamedShelfBookmarksShareTheCurrentTitleAndStaySeparateFromTheDirectFolder() throws IOException {
        readImageFolder();

        renameBookWithMixedBookmarks();
        reopen();

        expectIndependentGroupsWithCurrentTitle();
    }

    @Test
    void aCaseOnlyRenameKeepsTheActualPageSpellingIfTheOldNameStillResolves() throws IOException, SQLException {
        readImageFolder();

        renamePageForRepair();
        rejectDelayedShelfWrites();
        confirmReimport();
        reopen();

        expectPageIdentityForThisFileSystem();
    }

    @ParameterizedTest(name = "Replacement previously imported = {0}")
    @ValueSource(booleans = {false, true})
    void removingAndReimportingTheReplacementLeavesTheOriginalBookOffline(boolean previouslyImported)
            throws IOException, SQLException {
        readImageFolder();

        replaceBookAtSamePath(previouslyImported);
        rejectDelayedShelfWrites();
        reopen();
        expectSeparateOwners();

        removeAndRediscoverReplacement();
        reopen();
        expectSeparateOwners();
    }

    @Test
    void anUnmarkedBookAtTheOldPathCannotInheritDirectReadsAfterAMove() throws IOException {
        readImageFolder();
        readOriginalDirectly();

        reusePathAfterMove();
        assertDirectReadUnavailable();
        rediscoverReplacement();
        assertDirectReadUnavailable();

        restoreOriginal();
        assertOriginalDirectRead();
    }

    @Test
    void aReplacementCannotAcquireDirectReadsByLosingItsMarker() throws IOException {
        readImageFolder();
        readOriginalDirectly();
        replaceBookAtSamePath(false);
        assertDirectReadUnavailable();

        removeReplacement();
        rejectLateDirectOpening();
        assertDirectReadUnavailable();
        rediscoverReplacement();
        assertDirectReadUnavailable();

        restoreOriginal();
        assertOriginalDirectRead();
    }

    @Test
    void forgettingADirectReplacementCannotReleaseThePreviousShelfIdentity() throws IOException, SQLException {
        readImageFolder();
        openAndForgetReplacement();

        rediscoverReplacement();

        expectSeparateOwners();
    }

    @Test
    void aReturningMarkerDisplacesTheOtherOwnerAtThatPath() throws IOException {
        readImageFolder();
        replaceBookAtSamePath(false);

        returnOriginalToItsPath();

        expectRemovalToProtectTheOtherOwner();
    }

    @Test
    void reimportOfAPreviouslyUnmarkedBookRequiresTheMarkerSeenOnRefresh() throws IOException {
        changeUnmarkedBookAndOpenDirectly();
        reopen();

        rejectSwappedMarker();
        reimportWithObservedMarker();

        expectRepairedBookAndDirectPosition();
    }
}
