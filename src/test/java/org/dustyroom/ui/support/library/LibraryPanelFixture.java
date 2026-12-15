package org.dustyroom.ui.support.library;

import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.state.ViewerTheme;
import org.dustyroom.ui.components.BookCard;
import org.dustyroom.ui.library.LibraryController;
import org.dustyroom.ui.library.LibraryPanel;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.support.Components;
import org.dustyroom.ui.support.SwingFixture;
import org.dustyroom.ui.support.session.SessionView;
import org.dustyroom.ui.utils.UiUtils;
import org.junit.jupiter.api.AfterEach;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.JButton;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

public abstract class LibraryPanelFixture extends SwingFixture {
    protected final LibrarySnapshot firstImport = json("/ui/first-import.json", LibrarySnapshot.class);
    private final ShelfData shelf = json("/ui/shelf.json", ShelfData.class);
    private final AsyncViewerSession session = new AsyncViewerSession(new SessionView());
    protected LibraryPanel panel;

    protected void openEmptyLibrary(ViewerTheme theme) {
        assertTrue(UiUtils.installTheme(theme));
        panel = new LibraryController(session, file -> fail("Unexpected open " + file)).panel();
        panel.setSize(shelf.getViewport());
        panel.showCollection();
    }

    protected void switchTheme(ViewerTheme theme) {
        assertTrue(UiUtils.installTheme(theme));
        SwingUtilities.updateComponentTreeUI(panel);
    }

    protected void openChapters() {
        Components.layout(panel);
        String title = firstImport.getWorks().getFirst().getTitle();
        JButton book = Components.find(panel, JButton.class)
                .filter(button -> title.equals(button.getText()))
                .findFirst()
                .orElseThrow();
        book.doClick(0);
        assertTrue(Components.find(panel, JTable.class).findAny().isPresent(), "Chapter list");
    }

    protected void checkShelfBackground() {
        Components.layout(panel);
        JScrollPane collection = Components.find(panel, JScrollPane.class)
                .findFirst()
                .orElseThrow();
        JViewport viewport = collection.getViewport();
        BookCard card = Components.find(viewport, BookCard.class)
                .findFirst()
                .orElseThrow();

        assertEquals(UIManager.getColor("Panel.background"), card.getBackground(), "Book card");
        assertEquals(UIManager.getColor("Panel.background"), viewport.getView().getBackground(), "Shelf");
        assertEquals(UIManager.getColor("Viewport.background"), viewport.getBackground(), "Viewport");
        assertEquals(UIManager.getColor("ScrollPane.background"), collection.getBackground(), "Scroll pane");
    }

    @AfterEach
    final void closeSession() throws InterruptedException {
        CountDownLatch closed = new CountDownLatch(1);
        session.close(closed::countDown);
        assertTrue(closed.await(5, TimeUnit.SECONDS), "Library session did not close");
    }
}
