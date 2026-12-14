package org.dustyroom.ui.support.files;

import lombok.Getter;
import org.dustyroom.ui.components.FileDropHandler;
import org.dustyroom.ui.support.Edt;

import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JPanel;
import javax.swing.TransferHandler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Getter
public final class DropCase {
    private String name;
    private List<String> files;
    private String text;
    private boolean accepted;
    private List<String> expectedOpen;
    private List<String> expectedErrors;

    public void dropAndCheck() {
        List<File> opened = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        boolean imported = Edt.call(() -> {
            FileDropHandler handler = new FileDropHandler(opened::add, errors::add);
            Transferable payload = text == null ? new FileListTransfer(paths(files)) : new StringSelection(text);
            boolean result = handler.importData(new TransferHandler.TransferSupport(new JPanel(), payload));
            assertTrue(errors.isEmpty(), "Drop feedback should follow the native handshake");
            return result;
        });

        Edt.run(() -> {
            assertEquals(accepted, imported, name);
            assertEquals(paths(expectedOpen), opened, name);
            assertEquals(expectedErrors, errors, name);
        });
    }

    private List<File> paths(List<String> names) {
        return names
                .stream()
                .map(File::new)
                .toList();
    }
}
