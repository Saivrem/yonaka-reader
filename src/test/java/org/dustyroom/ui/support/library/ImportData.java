package org.dustyroom.ui.support.library;

import lombok.Getter;
import org.dustyroom.be.models.library.LibraryImport;

import java.util.List;
import javax.swing.table.TableModel;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Getter
public final class ImportData {
    private List<LibraryImport> works;
    private String edit;
    private List<LibraryImport> initial;
    private List<LibraryImport> archiveOnly;
    private List<LibraryImport> bothChapters;

    public void selectArchiveAndRenameWork(TableModel table) {
        table.setValueAt(true, 1, 0);
        table.setValueAt(edit, 0, 1);
        assertEquals(archiveOnly.getFirst().getTitle(), table.getValueAt(1, 1));
    }

    public void selectBothChaptersOnly(TableModel table) {
        table.setValueAt(true, 0, 0);
        table.setValueAt(false, 2, 0);
    }
}
