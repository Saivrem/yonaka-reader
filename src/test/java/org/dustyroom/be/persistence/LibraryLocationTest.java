package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.LibraryLocationFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.sql.SQLException;

class LibraryLocationTest extends LibraryLocationFixture {
    @ParameterizedTest(name = "Move {0}")
    @CsvFileSource(resources = "/storage/targets/location-types.csv")
    void movingABookWithItsMarkerRebindsPagesAndBookmarks(String scenario, boolean archive)
            throws IOException, SQLException {
        readBook(archive);

        moveBookWithMarker();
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

        renamePageAndConfirmReimport();
        reopen();

        expectPageIdentityForThisFileSystem();
    }

    @Test
    void anUnknownMarkerAtTheSamePathLeavesTheOriginalBookOffline() throws IOException, SQLException {
        readImageFolder();

        replaceBookAtSamePath();
        reopen();

        expectSeparateOwners();
    }
}
