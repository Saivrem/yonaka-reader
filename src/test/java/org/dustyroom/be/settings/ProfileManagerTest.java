package org.dustyroom.be.settings;

import org.dustyroom.support.storage.ProfileFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class ProfileManagerTest extends ProfileFixture {
    @Test
    void movesProfileAndReopensItsSettingsWithoutCopy() throws IOException {
        createStandardProfile();

        moveProfile();

        assertMovedProfile();
    }

    @Test
    void opensExistingProfileWithoutMergingOrChangingEitherDatabase() throws IOException {
        createBothProfiles();

        selectExistingProfile();

        assertBothUnchanged();
    }

    @Test
    void rollsBackMoveWhenSelectorCannotBeWritten() throws IOException {
        createStandardProfile();
        blockSelector();

        assertThrows(IOException.class, this::moveProfile);

        assertMoveRolledBack();
    }

    @Test
    void completesInterruptedMoveUsingMetadataOnly() throws IOException {
        createStandardProfile();
        ProfileSwitchJournal.begin(standard, source, selected);
        moveDatabaseOnly();

        assertMovedProfile();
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

        assertOverrideSelected();
        assertNoReplacement();
    }
}
