package org.dustyroom.be.utils;

import org.dustyroom.support.storage.BatchFixture;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class SqliteQueryTest extends BatchFixture {
    @Test
    void aCommittedRowSurvivesBothAutoCommitAndCleanupFailures() throws SQLException {
        commitWithFailingCleanup();

        assertOnlyCompleteRowStored();
    }

    @Test
    void incompleteBatchRowCannotReuseValuesFromPreviousRow() throws SQLException {
        addCompleteRow();

        assertThrows(SQLException.class, this::addIncompleteRow);
        saveBatch();

        assertOnlyCompleteRowStored();
    }
}
