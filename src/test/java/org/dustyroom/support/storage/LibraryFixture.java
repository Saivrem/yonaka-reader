package org.dustyroom.support.storage;

import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.BookState;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class LibraryFixture extends BasePersistenceTest {
    private final LibraryChanges changes = json("/storage/library/changes.json", LibraryChanges.class);
    private LibraryWork original;
    private LibraryWork standaloneWork;
    private BookState progress;
    private Path file;

    private LibraryImport selection() {
        LibraryImport input = json("/storage/library/import.json", LibraryImport.class);
        input.setRoot(directory.resolve(input.getRoot()).toString());
        input.getSources().forEach(this::resolvePath);
        return input;
    }

    private void resolvePath(LibrarySource source) {
        source.setPath(directory.resolve(source.getPath()).toString());
    }

    protected final void saveHiddenProgress() throws IOException, SQLException {
        saveProgress("library");
        execute("hide-history", progress.getSourceId());
    }

    protected final void saveVisibleProgress() throws IOException, SQLException {
        saveProgress("overlap");
    }

    private void saveProgress(String name) throws IOException, SQLException {
        progress = book(name);
        file = writeUserBook(progress.getSourceId());
        progress.setSourceId(file.toString());
        store().saveBook(progress);
        execute("set-timestamp", changes.getLastRead(), progress.getSourceId());
    }

    protected final void importSeries() {
        store().importLibrary(selection());
        if (original == null) {
            original = store().libraryWorks().getFirst();
            assertFalse(original.getId().isBlank());
            assertTrue(original.getAddedAt() > 0);
            assertNotEquals(original.getChapters().getFirst().getId(), original.getChapters().getLast().getId());
        }
    }

    protected final void markLastChapterFinished() {
        store().finishChapter(original.getChapters().getLast().getId(), true);
    }

    protected final void renameSeries() {
        store().renameLibrary(original.getId(), changes.getRenamed());
    }

    protected final void removeSeries() {
        store().removeLibrary(original.getId());
    }

    protected final void resetLibrary() {
        store().reset();
        original = null;
    }

    protected final void renameBeforeOverlap() throws SQLException {
        store().renameLibrary(original.getId(), changes.getOverlappingTitle());
        // Ensure a deterministic order even if both works are imported in the same millisecond.
        execute("set-import-time", changes.getAddedAt(), original.getId());
        original.setAddedAt(changes.getAddedAt());
    }

    protected final void importOverlappingBatch() {
        List<LibraryImport> batch = changes.getOverlappingSources()
                                           .stream()
                                           .map(this::standalone)
                                           .toList();
        store().importWorks(batch);
        if (standaloneWork == null) {
            standaloneWork = store().libraryWorks().getFirst();
            assertNotEquals(original.getId(), standaloneWork.getId());
            assertTrue(standaloneWork.getAddedAt() > original.getAddedAt());
        }
    }

    protected final void blockSecondWork() throws SQLException {
        store();
        execute("block-chapter");
    }

    protected final void importBlockedBatch() {
        store().importWorks(List.of(selection(), standalone(changes.getRejectedSource())));
    }

    protected final void assertNoStoredWorksOrChapters() throws SQLException {
        assertEmptyLibrary();
        assertEquals(0, scalar("imported-rows"), "Remaining works and chapters");
    }

    private void assertEmptyLibrary() {
        assertEquals(List.of(), store().libraryWorks());
    }

    protected final void assertImported() {
        assertSeries("imported", 0);
    }

    protected final void assertRestored() throws IOException {
        assertBookUntouched(file);
        assertSeries("restored", 1);
    }

    private void assertSeries(String name, int completed) {
        LibraryWork expected = expectedWork(name, original);
        List<LibraryWork> works = store().libraryWorks();
        assertEquals(List.of(expected), works, name);
        assertEquals(expected.getChapters().getLast(), works.getFirst().getResumeChapter());
        assertEquals(completed, works.getFirst().getCompleted());
        assertEquals(List.of(), store().recentBooks(12));
        assertSaved(progress);
    }

    private LibraryWork expectedWork(String name, LibraryWork identity) {
        LibraryWork work = json("/storage/library/" + name + ".json", LibraryWork.class);
        work.setRoot(directory.resolve(work.getRoot()).toString());
        work.setId(identity.getId()).setAddedAt(identity.getAddedAt());
        assertEquals(work.getChapters().size(), identity.getChapters().size(), name);
        for (int index = 0; index < work.getChapters().size(); index++) {
            LibraryChapter chapter = work.getChapters().get(index);
            chapter.setId(identity.getChapters().get(index).getId());
            resolvePath(chapter.getSource());
        }
        return work;
    }

    protected final void assertOverlappingImport() throws IOException {
        assertBookUntouched(file);
        List<LibraryWork> works = store().libraryWorks();
        assertEquals(List.of(expectedWork("standalone", standaloneWork), expectedWork("overlap", original)), works);
        assertEquals(1, works.getLast().getCompleted());
        assertSaved(progress);
    }

    protected final void assertProgressRetained() throws IOException {
        assertBookUntouched(file);
        assertSaved(progress);
        assertEmptyLibrary();
    }

    protected final void assertLibraryReset() throws IOException, SQLException {
        assertNoStoredWorksOrChapters();
        assertClearedHistoryAndIntactBook();
    }

    protected final void assertFreshImport() throws IOException {
        assertEquals(List.of(expectedWork("after-reset", original)), store().libraryWorks());
        assertClearedHistoryAndIntactBook();
    }

    private void assertClearedHistoryAndIntactBook() throws IOException {
        assertTrue(store().recentBooks(12).isEmpty());
        assertTrue(store().book(progress.getSourceId()).isEmpty());
        assertBookUntouched(file);
    }
}
