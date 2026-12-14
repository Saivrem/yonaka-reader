package org.dustyroom.be.settings;

import org.dustyroom.support.storage.ProfileFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProfileManagerTest extends ProfileFixture {
    @Test
    void movesProfileAndReopensItsSettingsWithoutCopy() throws IOException {
        createStandardProfile();

        ProfileManager.switchProfile(standard, source, target, false);

        assertFalse(Files.exists(source));
        assertEquals(selected, resolve());
        assertStandardSettings(selected);
        assertFalse(Files.exists(ProfileSwitchJournal.file(standard)));
    }

    @Test
    void opensExistingProfileWithoutMergingOrChangingEitherDatabase() throws IOException {
        createBothProfiles();

        ProfileManager.switchProfile(standard, source, target, true);

        assertEquals(selected, resolve());
        assertBothUnchanged();
    }

    @Test
    void rollsBackMoveWhenSelectorCannotBeWritten() throws IOException {
        createStandardProfile();
        blockSelector();

        assertThrows(IOException.class, () -> ProfileManager.switchProfile(standard, source, target, false));

        assertStandardSettings(source);
        assertFalse(Files.exists(selected));
        assertFalse(Files.exists(ProfileSwitchJournal.file(standard)));
    }

    @Test
    void completesInterruptedMoveUsingMetadataOnly() throws IOException {
        createStandardProfile();
        ProfileSwitchJournal.begin(standard, source, selected);
        moveDatabaseOnly();

        assertEquals(selected, resolve());
        assertStandardSettings(selected);
        assertFalse(Files.exists(ProfileSwitchJournal.file(standard)));
    }

    @Test
    void missingSelectedProfileDoesNotCreateEmptyReplacement() throws IOException {
        ProfileManager.writePointer(standard, missing);

        assertThrows(IllegalStateException.class, this::resolve);
        assertNoReplacement();
    }

    @Test
    void explicitPathOverridesMissingSelectedProfile() throws IOException {
        ProfileManager.writePointer(standard, missing);

        assertEquals(override.resolve("reader.sqlite3"), ProfileManager.resolve(standard, override.toString()));
        assertNoReplacement();
    }
}
