package org.dustyroom.support.storage;

import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.be.settings.ProfileManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
        assertStandardSettings(selected);
        assertLayout(expected.getMoved());
    }

    protected final void assertMoveRolledBack() throws IOException {
        assertStandardSettings(source);
        assertLayout(expected.getRolledBack());
    }

    private void assertStandardSettings(Path path) {
        assertTrue(Files.isRegularFile(path), path.toString());
        try (SqliteReaderStore store = new SqliteReaderStore(path)) {
            assertEquals(json("/storage/settings/preferences.json", ReaderSettings.class), store.settings());
        }
    }

    protected final void assertBothUnchanged() throws IOException {
        assertEquals(selected, resolve());
        assertArrayEquals(beforeSource, Files.readAllBytes(source));
        assertArrayEquals(beforeTarget, Files.readAllBytes(selected));
        assertLayout(expected.getExisting());
    }

    protected final void assertOverrideSelected() {
        assertEquals(override.resolve("reader.sqlite3"), ProfileManager.resolve(standard, override.toString()));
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
