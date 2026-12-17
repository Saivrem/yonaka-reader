package org.dustyroom.be.settings;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.io.StagedFile;
import org.dustyroom.be.persistence.schema.ProfileSql;
import org.dustyroom.be.persistence.schema.ReaderSchema;
import org.dustyroom.be.persistence.schema.SqlitePragmas;
import org.dustyroom.be.utils.SqliteUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.*;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/**
 * Resolves and switches V2 profiles independently of legacy databases and their selectors.
 */
@UtilityClass
public class ProfileManager {
    public static final String DATABASE_NAME = "reader-v2.sqlite3";
    private static final String POINTER_NAME = "reader-v2.path";

    public static Path resolve(Path standardDirectory, String override) {
        if (override != null && !override.isBlank()) {
            return Path.of(override).toAbsolutePath().normalize().resolve(DATABASE_NAME);
        }
        try {
            ProfileSwitchJournal.recover(standardDirectory);
        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException(I18n.text("profile.pendingFailed"), exception);
        }
        Path pointer = standardDirectory.resolve(POINTER_NAME);
        if (!Files.exists(pointer)) {
            return standardDirectory.resolve(DATABASE_NAME);
        }
        try {
            Path selected = Path.of(Files.readString(pointer, StandardCharsets.UTF_8).strip());
            if (!selected.isAbsolute()) {
                throw new IOException(I18n.text("errors.profile_path_must_be_absolute"));
            }
            Path database = selected.resolve(DATABASE_NAME);
            if (!Files.isRegularFile(database)) {
                throw new IOException(I18n.text("profile.unavailable", selected));
            }
            return database.normalize();
        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException(I18n.text("profile.resolveFailed"), exception);
        }
    }

    public static boolean containsProfile(Path directory) {
        return Files.exists(directory.resolve(DATABASE_NAME));
    }

    public static Path validateTarget(Path currentDatabase, Path target, boolean existing) throws IOException {
        if (!currentDatabase.endsWith(DATABASE_NAME)) {
            throw new IOException(I18n.text("profile.invalidDatabase"));
        }
        Path directory = target.toAbsolutePath().normalize();
        Files.createDirectories(directory);
        if (Files.isSameFile(currentDatabase.getParent(), directory)) {
            throw new IOException(I18n.text("errors.this_is_already_the_active_data_directory"));
        }
        if (!Files.isWritable(directory)) {
            throw new IOException(I18n.text("errors.the_selected_folder_is_not_writable"));
        }
        Path database = directory.resolve(DATABASE_NAME);
        if (existing != Files.exists(database, NOFOLLOW_LINKS)) {
            throw new IOException(I18n.text("profile.targetChanged"));
        }
        if (!existing && (Files.exists(directory.resolve(DATABASE_NAME + "-wal"))
                || Files.exists(directory.resolve(DATABASE_NAME + "-shm")))) {
            throw new IOException(I18n.text("profile.unfinished"));
        }

        validateSqlite(existing ? database : currentDatabase);
        if (!existing) {
            ProfileThumbnails.validateMove(currentDatabase, database);
        }
        return directory;
    }

    /**
     * Caller must close its ReaderStore and drain pending saves first.
     */
    public static void switchProfile(Path standardDirectory, Path currentDatabase, Path target, boolean existing) throws IOException {
        Path directory = validateTarget(currentDatabase, target, existing);
        Path destination = directory.resolve(DATABASE_NAME);
        if (existing) {
            writePointer(standardDirectory, directory);
            return;
        }

        finishJournal(currentDatabase);
        Path staging = ProfileSwitchJournal.begin(standardDirectory, currentDatabase, destination);
        boolean moved = false;
        try {
            ProfileThumbnails.copy(currentDatabase, destination, staging);
            Files.move(currentDatabase, destination);
            moved = true;
            writePointer(standardDirectory, directory);
        } catch (IOException exception) {
            try {
                if (moved) {
                    Files.move(destination, currentDatabase);
                }
                ProfileSwitchJournal.finish(standardDirectory, destination, currentDatabase, staging);
            } catch (IOException rollback) {
                exception.addSuppressed(rollback);
            }
            throw exception;
        }

        try {
            ProfileSwitchJournal.finish(standardDirectory, currentDatabase, destination, staging);
        } catch (IOException ignored) {
            // The new profile is complete. Its journal retries cleanup on startup.
        }
    }

    static void validateSqlite(Path database) throws IOException {
        if (!Files.isRegularFile(database, NOFOLLOW_LINKS)) {
            throw new IOException(I18n.text("profile.invalidDatabase"));
        }
        try (Connection connection = SqliteUtils.connect(database);
             Statement sql = connection.createStatement()) {
            try (ResultSet rows = sql.executeQuery(SqlitePragmas.READ_VERSION)) {
                if (!rows.next() || rows.getInt(1) != ReaderSchema.VERSION) {
                    throw new IOException(I18n.text("database.unsupportedSchema"));
                }
            }
            ReaderSchema.verifyLayout(sql);
            try (ResultSet rows = sql.executeQuery(ProfileSql.CHECK_DATABASE)) {
                if (!rows.next() || !"ok".equals(rows.getString(1))) {
                    throw new IOException(I18n.text("profile.invalidDatabase"));
                }
            }
        } catch (SQLException exception) {
            throw new IOException(I18n.text("errors.cannot_open_the_selected_profile"), exception);
        }
    }

    private static void finishJournal(Path database) throws IOException {
        try (Connection connection = SqliteUtils.connect(database);
             Statement sql = connection.createStatement()) {
            sql.execute(SqlitePragmas.BUSY_TIMEOUT);
            try (ResultSet rows = sql.executeQuery(ProfileSql.CHECKPOINT)) {
                if (rows.next() && rows.getInt(1) != 0) {
                    throw new IOException(I18n.text("errors.the_profile_is_in_use_by_another_reader"));
                }
            }
            try (ResultSet rows = sql.executeQuery(ProfileSql.CLOSE_JOURNAL)) {
                if (!rows.next() || !"delete".equalsIgnoreCase(rows.getString(1))) {
                    throw new IOException(I18n.text("errors.the_profile_is_still_in_use"));
                }
            }
        } catch (SQLException exception) {
            throw new IOException(I18n.text("profile.journalBusy"), exception);
        }
    }

    static void writePointer(Path standardDirectory, Path directory) throws IOException {
        Files.createDirectories(standardDirectory);
        try {
            StagedFile.write(standardDirectory.resolve(POINTER_NAME), output -> output.write(directory.toString()),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            throw new IOException(I18n.text("profile.atomicUpdateFailed"), exception);
        }
    }
}
