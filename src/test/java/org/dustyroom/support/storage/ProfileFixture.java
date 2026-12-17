package org.dustyroom.support.storage;

import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.be.settings.ProfileManager;
import org.dustyroom.be.utils.SqliteUtils;
import org.dustyroom.support.books.ImageTestFixtures;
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

import static org.dustyroom.support.TestResources.bytes;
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
    private String thumbnail;
    private byte[] beforeThumbnail;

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
        thumbnail = expected.getSharedId();
        beforeThumbnail = bytes("/books/samples/blue.png");
        Files.createDirectories(standard.resolve("thumbs"));
        Files.write(cover(standard), beforeThumbnail);
        addConflictingThumbnail();
        beforeSource = Files.readAllBytes(source);
        beforeTarget = Files.readAllBytes(selected);
    }

    protected final void createIncompatibleProfile(String change) throws IOException, SQLException {
        createBothProfiles();
        beforeTarget = changeLayout(selected, change);
    }

    protected final void createIncompatibleSource(String change) throws IOException, SQLException {
        createStandardProfile();
        beforeSource = changeLayout(source, change);
    }

    static byte[] changeLayout(Path database, String change) throws IOException, SQLException {
        try (Connection connection = SqliteUtils.connect(database);
             Statement statement = connection.createStatement()) {
            statement.execute(change);
        }
        return Files.readAllBytes(database);
    }

    private void createProfile(Path path, String name) {
        try (SqliteReaderStore store = new SqliteReaderStore(path)) {
            store.saveSettings(settings(name));
        }
    }

    protected final void createIllustratedProfile() throws IOException {
        createStandardProfile();
        Path book = ImageTestFixtures.writeZip(root.resolve("Book.cbz"), "cover.png");
        LibrarySource chapter = new LibrarySource(book.toString(), "Book", false);
        try (SqliteReaderStore store = new SqliteReaderStore(source)) {
            store.importWorks(List.of(new LibraryImport(book.toString(), chapter.getTitle(), List.of(chapter))));
            thumbnail = store.libraryWorks().getFirst().getThumbnailId();
        }
        beforeThumbnail = Files.readAllBytes(cover(standard));
    }

    private Path cover(Path folder) {
        return folder.resolve("thumbs").resolve(thumbnail + ".png");
    }

    protected final void addUnrelatedFile() throws IOException {
        Files.write(standard.resolve("thumbs/keep.png"), bytes("/books/samples/cover.png"));
    }

    protected final void addConflictingThumbnail() throws IOException {
        Files.createDirectories(target.resolve("thumbs"));
        Files.write(cover(target), bytes("/books/samples/cover.png"));
    }

    protected final void redirectProfilePart(String part) throws IOException {
        if ("database".equals(part)) {
            Path original = Files.move(source, standard.resolve("data.sqlite3"));
            Files.createSymbolicLink(source, original.getFileName());
            return;
        }
        Path folder = standard.resolve("thumbs");
        Files.move(folder, missing);
        Files.createSymbolicLink(folder, missing);
    }

    protected final void assertProfileUnmoved() throws IOException {
        assertEquals(source, resolve());
        assertFalse(Files.exists(standard.resolve("reader-v2.path")));
        assertCoverRolledBack();
    }

    protected final void interruptThumbnailCopy(Path staging) throws IOException {
        copyThumbnailOnly();
        Files.createFile(staging);
    }

    protected final void copyThumbnailOnly() throws IOException {
        Files.createDirectories(target.resolve("thumbs"));
        Files.copy(cover(standard), cover(target));
    }

    protected final void replaceOldThumbnailDirectory() throws IOException {
        // Simulate an inaccessible cleanup path without depending on platform permissions.
        Path folder = standard.resolve("thumbs");
        Files.move(folder, missing);
        Files.write(folder, bytes("/books/samples/blue.png"));
    }

    protected final void assertMovedDespiteCleanupFailure() throws IOException {
        assertCoverInActiveProfile(selected);
        assertEquals(selected, resolve());
        assertArrayEquals(bytes("/books/samples/blue.png"), Files.readAllBytes(standard.resolve("thumbs")));
        assertArrayEquals(beforeThumbnail, Files.readAllBytes(missing.resolve(thumbnail + ".png")));
    }

    protected final void openWhileAnotherReaderWrites() throws IOException, SQLException {
        Path orphan = standard.resolve("thumbs").resolve(expected.getSharedId() + ".png");
        Files.copy(cover(standard), orphan);
        try (Connection writer = SqliteUtils.connect(source);
             Statement sql = writer.createStatement()) {
            sql.execute(text("/storage/sql/hold-writer.sql"));
            assertSettings(source, "preferences");
            assertArrayEquals(beforeThumbnail, Files.readAllBytes(orphan));
        }
    }

    protected final void assertCleanupRetried() throws IOException {
        assertCoverInActiveProfile(source);
        assertFalse(Files.exists(standard.resolve("thumbs").resolve(expected.getSharedId() + ".png")));
    }

    protected final void assertCoverInActiveProfile(Path database) throws IOException {
        assertEquals(database, resolve());
        assertFalse(Files.exists(standard.resolve("reader-v2-switch.properties")));
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            assertEquals(thumbnail, store.libraryWorks().getFirst().getThumbnailId());
            assertArrayEquals(beforeThumbnail, Files.readAllBytes(cover(database.getParent())));
        }
    }

    protected final void assertInterruptedCopyRemoved(Path staging) throws IOException {
        assertCoverInActiveProfile(source);
        assertCoverRolledBack();
        assertFalse(Files.exists(staging));
    }

    protected final void assertCoverMoved() throws IOException {
        assertCoverInActiveProfile(selected);
        assertFalse(Files.exists(source));
        assertFalse(Files.exists(cover(standard)));
    }

    protected final void assertCoverRolledBack() throws IOException {
        assertTrue(Files.isRegularFile(source));
        assertFalse(Files.exists(selected));
        assertFalse(Files.exists(cover(target)));
        assertFalse(Files.exists(standard.resolve("reader-v2-switch.properties")));
        assertArrayEquals(beforeThumbnail, Files.readAllBytes(cover(standard)));
    }

    protected final void assertUnrelatedFileStayedInPlace() throws IOException {
        assertArrayEquals(bytes("/books/samples/cover.png"), Files.readAllBytes(standard.resolve("thumbs/keep.png")));
        assertFalse(Files.exists(target.resolve("thumbs/keep.png")));
    }

    protected final void assertBothCoversIntact() throws IOException {
        assertArrayEquals(beforeThumbnail, Files.readAllBytes(cover(standard)));
        assertArrayEquals(bytes("/books/samples/cover.png"), Files.readAllBytes(cover(target)));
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
        assertProfileFilesIntact();
        assertLayout(expected.getExisting());
    }

    protected final void assertOriginalStillSelected() throws IOException {
        assertDefaultSelection();
        assertProfileFilesIntact();
    }

    protected final void assertNoMoveStarted() throws IOException {
        assertDefaultSelection();
        assertArrayEquals(beforeSource, Files.readAllBytes(source));
        assertFalse(Files.exists(selected));
    }

    private void assertDefaultSelection() {
        assertEquals(source, resolve());
        assertFalse(Files.exists(standard.resolve("reader-v2.path")));
        assertFalse(Files.exists(standard.resolve("reader-v2-switch.properties")));
    }

    private void assertProfileFilesIntact() throws IOException {
        assertArrayEquals(beforeSource, Files.readAllBytes(source));
        assertArrayEquals(beforeTarget, Files.readAllBytes(selected));
        assertBothCoversIntact();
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
