package org.dustyroom.ui.library;

import org.dustyroom.ui.support.library.ImportData;
import org.junit.jupiter.api.Test;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;

class LibraryImportTableModelTest {
    private final ImportData data = json("/ui/import.json", ImportData.class);
    private final LibraryImportTableModel table = new LibraryImportTableModel(data.getWorks());

    @Test
    void collectsCheckedRowsInOrderAndSharesTheEditedTitleAcrossChapters() {
        assertEquals(data.getInitial(), table.selection());
        selectArchiveAndRenameWork();
        assertEquals(data.getArchiveOnly(), table.selection());
        selectBothChaptersOnly();
        assertEquals(data.getBothChapters(), table.selection());
    }

    private void selectArchiveAndRenameWork() {
        table.setValueAt(true, 1, 0);
        table.setValueAt(data.getEdit(), 0, 1);
        assertEquals(data.getArchiveOnly().getFirst().getTitle(), table.getValueAt(1, 1));
    }

    private void selectBothChaptersOnly() {
        table.setValueAt(true, 0, 0);
        table.setValueAt(false, 2, 0);
    }
}
