package org.dustyroom.support.storage;

import org.dustyroom.be.utils.SqliteUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

import static org.dustyroom.support.TestResources.text;
import static org.junit.jupiter.api.Assertions.assertEquals;

public abstract class BatchFixture extends BasePersistenceTest {
    private Connection connection;
    private PreparedStatement insert;
    private String value;

    @BeforeEach
    protected final void prepareBatch() throws SQLException {
        execute("create-sample");
        value = text("/storage/sql/batch.txt").stripTrailing();
        connection = SqliteUtils.connect(database);
        insert = connection.prepareStatement(sql("insert-sample"));
    }

    protected final void addCompleteRow() throws SQLException {
        SqliteUtils.addBatch(insert, value);
    }

    protected final void addIncompleteRow() throws SQLException {
        SqliteUtils.addBatch(insert);
    }

    protected final void saveBatch() throws SQLException {
        insert.executeBatch();
    }

    protected final void assertOnlyCompleteRowStored() throws SQLException {
        assertEquals(value, scalar("read-sample"));
    }

    @AfterEach
    protected final void closeBatch() throws SQLException {
        try (Connection databaseConnection = connection;
             PreparedStatement statement = insert) {
            // Close the connection even if preparing the statement failed.
        }
    }
}
