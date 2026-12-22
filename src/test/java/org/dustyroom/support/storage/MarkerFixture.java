package org.dustyroom.support.storage;

import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.utils.SqliteUtils;
import org.junit.jupiter.api.BeforeEach;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public abstract class MarkerFixture extends BasePersistenceTest {
    private static final MarkerData DATA = json("/storage/markers/book.json", MarkerData.class);
    private Path folder;
    protected Path file;
    private Path fileMarker;
    private Path folderMarker;
    private Path offline;
    protected BookState direct;
    private BookState shelf;
    private BookState inFolder;
    private LibraryWork work;

    @BeforeEach
    protected final void prepareDocument() throws IOException {
        folder = Files.createDirectory(directory.resolve(DATA.getFolder()));
        file = writeUserBook(folder.resolve(DATA.getFilename()).toString());
        fileMarker = folder.resolve(DATA.getFileMarker());
        folderMarker = folder.resolve(DATA.getFolderMarker());
        direct = book("reset").setTarget(new ReadingTarget(file.toString(), null, null));
        inFolder = book("library").setTarget(direct.getTarget().withOpeningRoot(folder.toString()));
    }

    protected static String[] foreignContents() {
        return json("/storage/markers/foreign.json", String[].class);
    }

    protected static String[] folderSpellings() {
        String name = DATA.getFolder();
        return new String[]{name, alternateSpelling()};
    }

    protected static String alternateSpelling() {
        return DATA.getFolder().toLowerCase(Locale.ROOT);
    }

    protected final void useDirectSpelling(String name) throws IOException {
        Path spelling = directory.resolve(name).resolve(file.getFileName());
        if (!name.equals(DATA.getFolder())) {
            assumeTrue(Files.isRegularFile(spelling) && Files.isSameFile(spelling, file),
                    "Requires a volume with case-insensitive names");
        }
        direct.setTarget(direct.getTarget().withSourceId(spelling.toString()));
    }

    protected final void writeKnownMarker() throws IOException {
        Files.writeString(fileMarker, DATA.getContent());
    }

    protected static String originalMarkerId() {
        return DATA.getId();
    }

    protected final void assertSeparateMarkers() throws IOException {
        String fileId = BookMarker.create(file);
        String folderId = BookMarker.create(folder);
        assertNewMarker(file, fileMarker, fileId);
        assertNewMarker(folder, folderMarker, folderId);
        assertNotEquals(fileId, folderId);
        assertBookUntouched(file);
    }

    private void assertNewMarker(Path root, Path marker, String id) throws IOException {
        assertNotNull(id);
        assertEquals(id, UUID.fromString(id).toString());
        assertEquals(DATA.getContent().replace(DATA.getId(), id), Files.readString(marker));
        assertNull(BookMarker.create(root));
        assertEquals(id, BookMarker.read(root));
        assertTrue(BookMarker.isMarker(marker.getFileName().toString()));
        assertTrue(Files.isHidden(marker));
    }

    public static String replaceMarker(Path root, String expected) {
        UUID replacement = UUID.randomUUID();
        assertTrue(BookMarker.replace(root, expected, replacement), root.toString());
        return replacement.toString();
    }

    protected final void rejectConflictingFile(String content) throws IOException {
        Files.writeString(fileMarker, content);
        byte[] previous = Files.readAllBytes(fileMarker);
        assertUnmanaged(file);
        assertArrayEquals(previous, Files.readAllBytes(fileMarker));
        assertBookUntouched(file);
    }

    protected final void rejectLinkedMarker() throws IOException {
        Files.writeString(folderMarker, DATA.getContent());
        Files.createSymbolicLink(fileMarker, folderMarker);
        assertUnmanaged(file);
        assertTrue(Files.isSymbolicLink(fileMarker));
        assertEquals(DATA.getContent(), Files.readString(folderMarker));
    }

    protected final void replaceDocumentWithLink() throws IOException {
        assertEquals(DATA.getId(), BookMarker.read(file));
        Path moved = Files.move(file, directory.resolve(file.getFileName()));
        Files.createSymbolicLink(file, moved);
    }

    protected final void expectSidecarIgnored() throws IOException {
        assertFalse(BookMarker.missing(file));
        assertUnmanaged(file);
        assertKnownMarker();
    }

    protected final void rejectLinkedFolder() throws IOException {
        writeKnownMarker();
        Path alias = Files.createSymbolicLink(directory.resolve("alias"), folder);
        assertUnmanaged(alias.resolve(file.getFileName()));
        assertUnmanaged(alias);
        assertTrue(Files.notExists(folderMarker));
        assertKnownMarker();
    }

    protected final void openReadOnlyFolder() throws IOException {
        Set<PosixFilePermission> original = Files.getPosixFilePermissions(folder);
        try {
            Files.setPosixFilePermissions(folder, Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_EXECUTE));
            assumeFalse(Files.isWritable(folder), "The test user can bypass file permissions");
            openDirect();
            assertSaved(direct);
            assertMarkersGone();
        } finally {
            Files.setPosixFilePermissions(folder, original);
        }
    }

    private void assertUnmanaged(Path root) {
        assertNull(BookMarker.read(root));
        assertNull(BookMarker.create(root));
        assertFalse(BookMarker.replace(root, DATA.getId(), UUID.randomUUID()));
        BookMarker.remove(root, DATA.getId());
    }

    protected final void replaceConfirmedCopy() throws IOException {
        String replacement = replaceMarker(file, DATA.getId());
        assertNewMarker(file, fileMarker, replacement);
        assertNotEquals(DATA.getId(), replacement);
        assertFalse(BookMarker.replace(file, DATA.getId(), UUID.randomUUID()));
        BookMarker.remove(file, DATA.getId());
        assertEquals(replacement, BookMarker.read(file));
        assertBookUntouched(file);
    }

    protected final void openDirect() {
        saveOpening(direct);
    }

    protected final void resumeWithoutWritableMarker() {
        String owner = saveOpening(direct);
        assertEquals(DATA.getId(), owner);
        BookState next = book("library").setTarget(direct.getTarget());
        store().saveBook(next, owner, false);
        assertSaved(next);
    }

    protected final void replaceViaOriginalSpelling() {
        replaceMarker(file, DATA.getId());
        direct.setTarget(new ReadingTarget(file.toString(), null, null));
        saveOpening(direct);
        assertEquals(List.of(direct), store().recentBooks(2).getBooks());
    }

    protected final void loseDirectMarker() throws IOException {
        writeKnownMarker();
        openDirect();
        loseMarker();
    }

    protected final void loseMarker() throws IOException {
        Files.delete(fileMarker);
    }

    protected final void assertChangedMarker() {
        String id = BookMarker.read(file);
        assertNotNull(id);
        assertNotEquals(DATA.getId(), id);
    }

    protected final void assertNewDirectIdentity() throws SQLException {
        assertChangedMarker();
        assertEquals(BookMarker.read(file), scalar("direct-marker"));
        assertSaved(direct);
    }

    protected final void importAndRead() {
        store().importWorks(List.of(standalone(directory.relativize(file).toString())));
        work = store().libraryWorks().getFirst();
        shelf = book("library").setTarget(work.getChapters().getFirst().getTarget());
        saveOpening(shelf);
    }

    protected final void shareDocument() throws IOException, SQLException {
        writeKnownMarker();
        importAndRead();
        openDirect();
        reopen();
        assertEquals(DATA.getId(), store().libraryWorks().getFirst().getMarkerId());
        assertEquals(DATA.getId(), scalar("direct-marker"));
    }

    protected final void openFolder() {
        saveOpening(inFolder);
    }

    protected final void removeShelf() {
        store().removeLibrary(work.getId());
    }

    protected final void hideChapter() {
        removeRecent(List.of(shelf.getTarget()));
        assertSaved(shelf);
        assertEquals(List.of(), store().recentBooks(1).getBooks());
    }

    protected final void forgetDocument() {
        removeRecent(List.of(direct.getTarget()));
    }

    protected final void forgetFolder() {
        removeRecent(List.of(inFolder.getTarget()));
    }

    protected final void assertKnownMarker() throws IOException {
        assertEquals(DATA.getContent(), Files.readString(fileMarker));
        assertBookUntouched(file);
    }

    protected final void assertOnlyFolderMarked() throws IOException {
        assertTrue(Files.notExists(fileMarker));
        assertNotNull(BookMarker.read(folder));
        assertSaved(inFolder);
        assertBookUntouched(file);
    }

    protected final void assertMarkersGone() throws IOException {
        assertTrue(Files.notExists(fileMarker));
        assertTrue(Files.notExists(folderMarker));
        assertBookUntouched(file);
    }

    protected final void removeDocumentOnly() throws IOException {
        Files.delete(file);
    }

    protected final void assertMissingDocumentReleased() {
        assertTrue(Files.notExists(fileMarker));
        assertTrue(Files.notExists(file));
        assertTrue(Files.isDirectory(folder));
    }

    protected final void readCopiedDocument() throws IOException {
        writeKnownMarker();
        importAndRead();
        Path copy = Files.createDirectory(directory.resolve("copy"));
        Files.copy(file, copy.resolve(file.getFileName()));
        Files.copy(fileMarker, copy.resolve(fileMarker.getFileName()));
        file = copy.resolve(file.getFileName());
        fileMarker = copy.resolve(fileMarker.getFileName());
        direct.setTarget(direct.getTarget().withSourceId(file.toString()));
        openDirect();
    }

    protected final void failCopyAssignment(String phase) throws SQLException {
        try (Connection writer = SqliteUtils.connect(database);
             Statement statement = writer.createStatement()) {
            if ("commit".equals(phase)) {
                statement.executeUpdate(sql("reject-copy-commit"));
            } else {
                statement.execute(sql("hold-writer"));
            }
            assertThrowsExactly(IllegalStateException.class, () -> store().assignCopy(file, DATA.getId()));
            if ("commit".equals(phase)) {
                statement.execute(sql("allow-copy"));
            }
        }
    }

    protected final void assertOriginalCopyIdentity() throws IOException, SQLException {
        reopen();
        assertKnownMarker();
        assertEquals(DATA.getId(), scalar("direct-marker"));
        assertSaved(direct);
    }

    protected final void confirmCopyAndRemoveShelfEntry() {
        LibraryImport copy = standalone(directory.relativize(file).toString());
        assertEquals(LibraryMatch.COPY, store().matchLibrary(copy));
        assertTrue(store().assignCopy(file, DATA.getId()));
        LibraryWork added = store().importWorks(List.of(copy)).getWorks().getFirst();
        assertNotEquals(work.getId(), added.getId());
        store().removeLibrary(added.getId());
        assertEquals(work.getId(), store().libraryWorks().getFirst().getId());
    }

    protected final void disconnect() throws IOException {
        offline = Files.move(folder, directory.resolve("offline"));
    }

    protected final void shareRepairLocation() throws IOException, SQLException {
        writeKnownMarker();
        importAndRead();
        disconnect();
        String moved = offline.resolve(file.getFileName()).toString();
        execute("set-repair-root", moved, work.getId());
        direct.setTarget(direct.getTarget().withSourceId(moved));
        openDirect();
        assertEquals(DATA.getId(), scalar("direct-marker"));
    }

    protected final void assertRepairMarkerRetained() throws IOException {
        assertEquals(DATA.getContent(), Files.readString(offline.resolve(DATA.getFileMarker())));
        assertBookUntouched(offline.resolve(file.getFileName()));
    }

    protected final void assertRepairMarkerReleased() throws IOException {
        assertTrue(Files.notExists(offline.resolve(DATA.getFileMarker())));
        assertBookUntouched(offline.resolve(file.getFileName()));
    }

    protected final void rejectShelfDeletion() throws SQLException {
        execute("reject-work-removal");
    }

    protected final void assertDisconnectedUntouched() throws IOException {
        assertUnmanaged(file);
        assertTrue(Files.notExists(folder));
        assertRepairMarkerRetained();
        assertEquals(List.of(), store().recentBooks(1).getBooks());
    }
}
