package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.ReimportFixture;
import org.dustyroom.support.storage.JdbcFault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class ReimportTest extends ReimportFixture {
    @Test
    void pageKeysSurviveReorderingAcrossReimport() throws IOException, SQLException {
        changePages("reorder");

        confirmReimport();
        reopen();

        expectReorderedPositions();
    }

    @Test
    void caseOnlyChapterRenameKeepsProgressOnlyWhenTheOldPathStillResolves() throws IOException, SQLException {
        renameSecondChapterAndReorderFirst();

        confirmReimport();
        reopen();

        expectChapterIdentityForThisFileSystem();
    }

    @ParameterizedTest
    @ValueSource(strings = {"bookmark", "cursor"})
    void oneMissingReferenceResetsAllChaptersButKeepsDirectReads(String lost) throws IOException, SQLException {
        changePages(lost);

        confirmFromAnotherReader();
        rejectStaleChapterWrites();
        reopen();

        expectOnlyDirectProgress();
    }

    @Test
    void committedReimportWarnsAndReloadsOnTheSameSessionAfterCleanupFailure() throws IOException, SQLException {
        changePages("cursor");

        withTransactionFailure(JdbcFault.CLEANUP, "database.committed", SqliteReaderStore::new, this::reimportAndReload);
        reopen();

        expectOnlyDirectProgress();
    }

    @Test
    void failedReimportRestoresAllProgressAndLeavesTheWarning() throws IOException, SQLException {
        changePages("bookmark");
        rejectRebuildWrite();

        assertThrowsExactly(IllegalStateException.class, this::confirmReimport);
        reopen();

        expectUnchanged(true);
    }

    @Test
    void aCopyDoesNotReplaceTheOriginalBeforeConfirmation() throws IOException {
        detectCopiedMarker();

        reopen();

        expectUnchanged(false);
    }

    @Test
    void movingASeriesRebindsOnlyShelfPositionsAndBookmarks() throws IOException {
        relocateSeries();

        reopen();

        expectUnchanged(false);
    }
}
