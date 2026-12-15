package org.dustyroom.ui.support.commands;

import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.ui.actions.ViewerActionState;
import org.dustyroom.ui.components.NavigationPanel;
import org.dustyroom.ui.components.ReaderIcon;
import org.dustyroom.ui.components.ReaderSurface;
import org.dustyroom.ui.i18n.UiText;
import org.dustyroom.ui.support.Components;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.WidgetLabels;

import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JToggleButton;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class ReaderFixture extends CommandFixture {
    private final ToolbarData toolbar = json("/ui/toolbar.json", ToolbarData.class);
    private final WidgetLabels[] labels = json("/ui/widgets.json", WidgetLabels[].class);
    private NavigationPanel panel;
    private JScrollPane reader;
    private ReaderSurface surface;
    private JPanel library;

    protected void openToolbar() {
        Edt.run(() -> panel = new NavigationPanel(viewer));
    }

    protected void checkPositionAcrossLanguages(int first, int last, int total, String position) {
        Edt.run(() -> {
            AbstractButton button = button(panel, viewer.goToPage());
            ViewerFrame frame = ViewerFrame.builder()
                    .firstPage(first)
                    .lastPage(last)
                    .pageCount(total)
                    .build();

            for (WidgetLabels expected : labels) {
                selectLanguage(expected.getLanguage());
                panel.setLoading(true);
                UiText.refresh();
                assertEquals(expected.getLoading(), button.getText(), expected.getLanguage());
                panel.updateState(frame);
                UiText.refresh();
                assertEquals(position, button.getText(), expected.getLanguage());
                panel.setLoading(true);
                panel.updateState(null);
                assertEquals(expected.getEmpty(), button.getText(), expected.getLanguage());
            }
        });
    }

    protected void checkToolbarLayout() {
        Edt.run(() -> {
            panel.setSize(toolbar.getAvailableWidth(), panel.getPreferredSize().height);
            Components.layout(panel);
            for (Component group : panel.getComponents()) {
                JPanel row = (JPanel) group;
                for (Component control : row.getComponents()) {
                    assertTrue(row.getVisibleRect().contains(control.getBounds()), control::toString);
                }
            }
            List<AbstractButton> buttons = Components.find(panel, AbstractButton.class).toList();
            List<String> actual = buttons
                    .stream()
                    .map(button -> (String) button.getAction().getValue(Action.ACTION_COMMAND_KEY))
                    .toList();
            assertEquals(List.copyOf(toolbar.getIcons().keySet()), actual);
            toolbar.getIcons().forEach((id, kind) -> {
                AbstractButton button = button(panel, action(id));
                if (kind == null) {
                    assertNull(button.getIcon(), id);
                } else {
                    assertEquals(kind, assertInstanceOf(ReaderIcon.class, button.getIcon(), id).kind(), id);
                    assertTrue(button.getText() == null || button.getText().isEmpty(), id);
                }
                assertEquals(0, button.getMnemonic(), id);
                assertFalse(button.isRequestFocusEnabled(), id);
                assertNotNull(button.getToolTipText(), id);
            });
        });
    }

    protected void showAndCheckToolbar(String name) {
        ToolbarState state = toolbar.getStates().get(name);
        Edt.run(() -> {
            ViewerFrame frame = state.frame();
            ViewerActionState.apply(viewer, frame, state.getFit(), state.isFullscreen());
            if (panel == null) {
                panel = new NavigationPanel(viewer);
            }
            panel.updateState(frame);
            assertEquals(state.getPosition(), button(panel, viewer.goToPage()).getText(), name);

            List<String> disabled = new ArrayList<>();
            List<String> selected = new ArrayList<>();
            for (String id : toolbar.getIcons().keySet()) {
                Action action = action(id);
                AbstractButton button = button(panel, action);
                assertEquals(action.isEnabled(), button.isEnabled(), id);
                if (!button.isEnabled()) {
                    disabled.add(id);
                }
                if (button instanceof JToggleButton toggle) {
                    assertEquals(state.getSelected().contains(id), action.getValue(Action.SELECTED_KEY), id);
                    if (toggle.isSelected()) {
                        selected.add(id);
                    }
                }
            }
            if (!viewer.exitFullscreen().isEnabled()) {
                disabled.add("exitFullscreen");
            }
            assertEquals(state.getDisabled(), disabled, name + " disabled actions");
            assertEquals(state.getSelected(), selected, name + " selected buttons");
        });
    }

    protected void showWelcome() {
        Edt.run(() -> {
            reader = new JScrollPane();
            surface = new ReaderSurface(reader, viewer.openFile());
            assertFalse(reader.isVisible());
        });
    }

    protected void showLibrary() {
        Edt.run(() -> {
            library = new JPanel();
            surface.setLibrary(library);
            surface.showLibrary();
            assertTrue(library.isVisible());
            assertFalse(reader.isVisible());
            assertTrue(Components.find(surface, JTabbedPane.class).findAny().isEmpty());
        });
    }

    protected void loadFromReaderAndReturnHome() {
        Edt.run(() -> {
            surface.showReading();
            surface.setLoading(true);
            surface.showWelcome();
            assertFalse(library.isVisible());
            assertFalse(reader.isVisible());
            checkStatus(toolbar.getWelcome());
        });
    }

    protected void checkWelcomeAcrossLanguages() {
        Edt.run(() -> {
            for (WidgetLabels expected : labels) {
                selectLanguage(expected.getLanguage());
                AbstractButton open = button(surface, viewer.openFile());
                assertEquals(expected.getTexts().getFirst(), open.getText(), expected.getLanguage());
                checkStatus(toolbar.getWelcome());
            }
        });
    }

    protected void loadFromWelcomeAndShowReader() {
        Edt.run(() -> {
            button(surface, viewer.openFile()).doClick(0);
            assertEquals(commands.getOpenInvocations(), invoked);
            surface.setLoading(true);
            checkStatus(toolbar.getOpening());
            surface.showReading();
            assertTrue(reader.isVisible());
        });
    }

    private void checkStatus(String expected) {
        List<String> status = Components.find(surface, JLabel.class)
                .filter(CommandFixture::visible)
                .map(JLabel::getText)
                .filter(text -> toolbar.getOpening().equals(text) || toolbar.getWelcome().equals(text))
                .toList();
        assertEquals(List.of(expected), status, "Reader status");
    }
}
