package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.NestedShelfFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class NestedShelfTest extends NestedShelfFixture {
    @Test
    void repeatScanKeepsBothPositionsAndBookmarks() throws IOException {
        importContainer();
        reopen();

        expectOriginal(false);
    }

    @Test
    void aMoveChangesOnlyTheOuterPath() throws IOException, SQLException {
        moveContainer();

        importContainer();
        reopen();

        expectRetained(false);
    }

    @Test
    void anotherCopyAtTheSamePathCannotInheritMatchingPagesOrBookmarks() throws IOException, SQLException {
        replaceWithIndependentCopy();

        importContainer();
        reopen();

        expectIndependentCopy();
    }

    @Test
    void replacingPicturesAtTheSameAddressesPreservesReferences() throws IOException, SQLException {
        replacePageContents();

        confirmReimport();
        reopen();

        expectRetained(false);
    }

    @Test
    void insertingAChapterAndAPageRetainsExactReferences() throws IOException, SQLException {
        changeContainer("expanded");

        confirmReimport();
        reopen();

        expectRetained(true);
    }

    @Test
    void addingAnImageBesideTheChaptersPreservesAllPositionsAndBookmarks() throws IOException {
        changeContainer("mixed");

        confirmReimport();
        reopen();

        expectOriginal(false);
    }

    @ParameterizedTest
    @ValueSource(strings = {"case-change", "missing-page", "replacement-readable"})
    void lostReferencesResetOnlyAfterConfirmation(String variant) throws IOException {
        changeContainer(variant);

        confirmReimport();
        reopen();

        expectReset();
    }

    @ParameterizedTest
    @ValueSource(strings = {"broken", "missing-and-broken", "replacement-broken",
            "replacement-empty-page.cbz", "replacement-oversize-page.cbz"})
    void unreadableChaptersDoNotResetProgress(String variant) throws IOException {
        changeContainer(variant);

        assertThrowsExactly(IllegalStateException.class, this::confirmReimport);
        reopen();

        expectOriginal(true);
    }

    @Test
    void aFlatArchiveWithOnlyAnEmptyImageCannotResetProgress() throws IOException {
        replaceWithEmptyImageArchive();

        assertThrowsExactly(IllegalStateException.class, this::confirmReimport);
        reopen();

        expectOriginal(true);
    }

    @ParameterizedTest
    @ValueSource(strings = {"flat-readable", "replacement-flat-partial.cbz"})
    void aFlatReplacementWithImageDataRetiresTheMissingChapters(String variant) throws IOException {
        changeContainer(variant);

        confirmReimport();
        reopen();

        expectFlatReplacement();
    }
}
