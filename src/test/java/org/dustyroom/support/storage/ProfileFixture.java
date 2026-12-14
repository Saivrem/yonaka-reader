package org.dustyroom.support.storage;

import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.be.settings.ProfileManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class ProfileFixture {
    @TempDir
    private Path root;
    protected Path standard;
    protected Path source;
    protected Path target;
    protected Path selected;
    protected Path missing;
    protected Path override;
    private byte[] beforeSource;
    private byte[] beforeTarget;

    @BeforeEach
    protected final void selectProfiles() throws IOException {
        standard = Files.createDirectory(root.resolve("standard"));
        source = standard.resolve("reader.sqlite3");
        target = root.resolve("selected");
        selected = target.resolve("reader.sqlite3");
        missing = root.resolve("missing");
        override = root.resolve("explicit");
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
            store.saveSettings(json("/storage/settings/" + name + ".json", ReaderSettings.class));
        }
    }

    protected final void blockSelector() throws IOException {
        Files.createDirectory(standard.resolve("profile.path"));
    }

    protected final void moveDatabaseOnly() throws IOException {
        Files.createDirectories(target);
        Files.move(source, selected);
    }

    protected final Path resolve() {
        return ProfileManager.resolve(standard, null);
    }

    protected final void assertStandardSettings(Path path) {
        assertTrue(Files.isRegularFile(path), path.toString());
        try (SqliteReaderStore store = new SqliteReaderStore(path)) {
            assertEquals(json("/storage/settings/preferences.json", ReaderSettings.class), store.settings());
        }
    }

    protected final void assertBothUnchanged() throws IOException {
        assertArrayEquals(beforeSource, Files.readAllBytes(source));
        assertArrayEquals(beforeTarget, Files.readAllBytes(selected));
    }

    protected final void assertNoReplacement() {
        assertFalse(Files.exists(source));
        assertFalse(Files.exists(missing.resolve("reader.sqlite3")));
    }
}
