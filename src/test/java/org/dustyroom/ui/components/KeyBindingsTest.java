package org.dustyroom.ui.components;

import org.dustyroom.ui.support.commands.ShortcutFixture;
import org.junit.jupiter.api.Test;

import static org.dustyroom.ui.components.KeyBindings.Context.BROWSING;
import static org.dustyroom.ui.components.KeyBindings.Context.EDITING;
import static org.dustyroom.ui.components.KeyBindings.Context.READING;

class KeyBindingsTest extends ShortcutFixture {
    @Test
    void libraryShortcutUpdatesTheMenuAndToolbarTogether() {
        bindCommands();
        assignLibraryShortcutAndInvokeAllEntrypoints();
    }

    @Test
    void savedShortcutTakesPrecedenceOverANewDefault() {
        bindConflictingShortcut();
        checkConflictWinner(true);
        useDefaults();
        checkConflictWinner(false);
    }

    @Test
    void editingSuspendsMenuAndWindowShortcutsAndReadingRestoresThem() {
        bindCommands();
        applyTypingShortcuts(READING);
        checkTypingShortcuts(READING);
        applyTypingShortcuts(EDITING);
        checkTypingShortcuts(EDITING);
        applyTypingShortcuts(BROWSING);
        checkTypingShortcuts(BROWSING);
        applyTypingShortcuts(READING);
        checkTypingShortcuts(READING);
    }

    @Test
    void bindsActionAcceleratorsAndSupportedAliases() {
        bindCommands();
        useDefaults();
        checkDefaultShortcuts();
        customizePairingAndDisableNextPage();
        checkCustomizedShortcuts();
        useDefaults();
        checkDefaultShortcuts();
    }
}
