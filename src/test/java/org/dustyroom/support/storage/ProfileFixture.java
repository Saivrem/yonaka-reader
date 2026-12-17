package org.dustyroom.support.storage;

import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.be.settings.ProfileManager;
import org.dustyroom.be.utils.SqliteUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.TestResources.text;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class ProfileFixture {
    @TempDir
    private Path root;
    protected Path standard;
    protected Path source;
    private Path target;
    protected Path selected;
    protected Path missing;
    private Path override;
    private final ProfileLayout expected = json("/storage/profiles.json", ProfileLayout.class);
    private final Map<Path, byte[]> legacyFiles = new LinkedHashMap<>();
    private byte[] beforeSource;
    private byte[] beforeTarget;

    @BeforeEach
    protected final void selectProfiles() throws IOException {
        standard = Files.createDirectory(root.resolve("standard"));
        source = standard.resolve(ProfileManager.DATABASE_NAME);
        target = root.resolve("selected");
        selected = target.resolve(ProfileManager.DATABASE_NAME);
        missing = root.resolve("missing");
        override = root.resolve("explicit");
    }

    protected final void createLegacyProfiles() throws IOException, SQLException {
        Files.createDirectories(target);
        Path original = standard.resolve("reader.sqlite3");
        Path previous = target.resolve("reader.sqlite3");
        Path pointer = standard.resolve("profile.path");
        Path journal = standard.resolve("profile-switch.properties");
        String[] statements = text("/storage/sql/legacy-profile.sql").split("\\R");
        for (Path database : List.of(original, previous)) {
            try (Connection connection = SqliteUtils.connect(database);
                 Statement sql = connection.createStatement()) {
                for (String statement : statements) {
                    sql.execute(statement);
                }
            }
        }

        Files.writeString(pointer, target.toString());
        Properties move = new Properties();
        move.setProperty("source", previous.toString());
        move.setProperty("target", original.toString());
        try (Writer output = Files.newBufferedWriter(journal)) {
            move.store(output, null);
        }
        for (Path path : List.of(original, previous, pointer, journal)) {
            legacyFiles.put(path, Files.readAllBytes(path));
        }
    }

    protected final void openFreshProfile() {
        assertFalse(ProfileManager.containsProfile(standard));
        assertFalse(ProfileManager.containsProfile(target));
        assertEquals(source, resolve());
        assertSettings(source, "defaults");
        assertTrue(ProfileManager.containsProfile(standard));
    }

    protected final void moveLegacyProfile() throws IOException {
        ProfileManager.switchProfile(standard, standard.resolve("reader.sqlite3"), target, false);
    }

    protected final void copyLegacyJournalToCurrentProfile() throws IOException {
        Files.copy(standard.resolve("profile-switch.properties"), standard.resolve("reader-v2-switch.properties"));
    }

    protected final void resetMovedProfile() {
        assertEquals(selected, resolve());
        try (SqliteReaderStore store = new SqliteReaderStore(selected)) {
            assertEquals(settings("preferences"), store.settings());
            store.reset();
        }
    }

    protected final void assertProfilesCoexist() throws IOException {
        assertEquals(selected, resolve());
        assertSettings(selected, "defaults");
        assertLegacyFilesUnchanged();
        assertLayout(expected.getCoexisting());
    }

    protected final void assertLegacyFilesUnchanged() throws IOException {
        for (Map.Entry<Path, byte[]> entry : legacyFiles.entrySet()) {
            assertArrayEquals(entry.getValue(), Files.readAllBytes(entry.getKey()), entry.getKey().toString());
        }
    }

    protected final void createStandardProfile() {
        createProfile(source, "preferences");
    }

    protected final void createBothProfiles() throws IOException {
        createStandardProfile();
        createProfile(selected, "fit-width");
        beforeSource = Files.readAllBytes(source);
        beforeTarget = Files.readAllBytes(selected);
    }

    private void createProfile(Path path, String name) {
        try (SqliteReaderStore store = new SqliteReaderStore(path)) {
            store.saveSettings(settings(name));
        }
    }

    protected final void blockSelector() throws IOException {
        Files.createDirectory(standard.resolve("reader-v2.path"));
    }

    protected final void moveDatabaseOnly() throws IOException {
        Files.createDirectories(target);
        Files.move(source, selected);
    }

    protected final void moveProfile() throws IOException {
        ProfileManager.switchProfile(standard, source, target, false);
    }

    protected final void selectExistingProfile() throws IOException {
        ProfileManager.switchProfile(standard, source, target, true);
    }

    protected final Path resolve() {
        return ProfileManager.resolve(standard, null);
    }

    protected final void assertMovedProfile() throws IOException {
        assertEquals(selected, resolve());
        assertSettings(selected, "preferences");
        assertLayout(expected.getMoved());
    }

    protected final void assertMoveRolledBack() throws IOException {
        assertTrue(Files.isRegularFile(source), source.toString());
        assertSettings(source, "preferences");
        assertLayout(expected.getRolledBack());
    }

    private void assertSettings(Path path, String name) {
        try (SqliteReaderStore store = new SqliteReaderStore(path)) {
            assertEquals(settings(name), store.settings());
        }
    }

    private ReaderSettings settings(String name) {
        return json("/storage/settings/" + name + ".json", ReaderSettings.class);
    }

    protected final void assertBothUnchanged() throws IOException {
        assertEquals(selected, resolve());
        assertArrayEquals(beforeSource, Files.readAllBytes(source));
        assertArrayEquals(beforeTarget, Files.readAllBytes(selected));
        assertLayout(expected.getExisting());
    }

    protected final void assertOverrideSelected() {
        assertEquals(override.resolve("reader-v2.sqlite3"), ProfileManager.resolve(standard, override.toString()));
    }

    protected final void assertNoReplacement() throws IOException {
        assertLayout(expected.getMissing());
    }

    private void assertLayout(List<String> layout) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            List<String> entries = files
                    .filter(path -> !path.equals(root))
                    .map(this::relativeName)
                    .sorted()
                    .toList();
            assertEquals(layout, entries);
        }
    }

    private String relativeName(Path path) {
        String name = root.relativize(path).toString().replace('\\', '/');
        return Files.isDirectory(path) ? name + "/" : name;
    }
}
