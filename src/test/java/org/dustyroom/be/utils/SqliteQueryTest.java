package org.dustyroom.be.utils;

import org.dustyroom.support.storage.BatchFixture;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class SqliteQueryTest extends BatchFixture {
    @Test
    void incompleteBatchRowCannotReuseValuesFromPreviousRow() throws SQLException {
        addCompleteRow();

        assertThrows(SQLException.class, () -> SqliteUtils.addBatch(insert));
        insert.executeBatch();

        assertOnlyCompleteRowStored();
    }
}
