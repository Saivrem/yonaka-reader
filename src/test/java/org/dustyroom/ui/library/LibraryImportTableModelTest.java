package org.dustyroom.ui.library;

import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.ImportData;
import org.junit.jupiter.api.Test;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;

class LibraryImportTableModelTest {
    private final ImportData data = json("/ui/import.json", ImportData.class);

    @Test
    void collectsCheckedRowsInOrderAndSharesTheEditedTitleAcrossChapters() {
        Edt.run(() -> {
            LibraryImportTableModel table = new LibraryImportTableModel(data.getWorks());
            assertEquals(data.getInitial(), table.selection());
            data.selectArchiveAndRenameWork(table);
            assertEquals(data.getArchiveOnly(), table.selection());
            data.selectBothChaptersOnly(table);
            assertEquals(data.getBothChapters(), table.selection());
        });
    }
}
