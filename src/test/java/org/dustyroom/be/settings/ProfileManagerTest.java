package org.dustyroom.be.settings;

import org.dustyroom.support.storage.ProfileFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class ProfileManagerTest extends ProfileFixture {
    @Test
    void firstLaunchIgnoresLegacyDatabasesSelectorAndPendingMove() throws IOException, SQLException {
        createLegacyProfiles();

        openFreshProfile();

        assertLegacyFilesUnchanged();
    }

    @Test
    void movingAndResettingTheActiveProfilePreservesBothLegacyDatabases() throws IOException, SQLException {
        createLegacyProfiles();
        createStandardProfile();

        moveProfile();
        resetMovedProfile();

        assertProfilesCoexist();
    }

    @Test
    void aLegacyDatabaseCannotBeMovedAsTheActiveProfile() throws IOException, SQLException {
        createLegacyProfiles();

        assertThrows(IOException.class, this::moveLegacyProfile);

        assertLegacyFilesUnchanged();
    }

    @Test
    void recoveryRejectsAJournalPointingAtLegacyDatabases() throws IOException, SQLException {
        createLegacyProfiles();
        copyLegacyJournalToCurrentProfile();

        assertThrows(IllegalStateException.class, this::resolve);

        assertLegacyFilesUnchanged();
    }

    @Test
    void movesProfileAndReopensItsSettingsWithoutCopy() throws IOException {
        createStandardProfile();

        moveProfile();

        assertMovedProfile();
    }

    @Test
    void movesStoredCoversWithoutTakingOtherFiles() throws IOException {
        createIllustratedProfile();
        addUnrelatedFile();

        moveProfile();

        assertCoverMoved();
        assertUnrelatedFileStayedInPlace();
    }

    @Test
    void rejectsAThumbnailCollisionWithoutReplacingEitherImage() throws IOException {
        createIllustratedProfile();
        addConflictingThumbnail();

        assertThrows(IOException.class, this::moveProfile);

        assertCoverInActiveProfile(source);
        assertBothCoversIntact();
    }

    @ParameterizedTest(name = "redirected {0}")
    @ValueSource(strings = {"database", "thumbnails"})
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void refusesToMoveLinkedProfileData(String part) throws IOException {
        createIllustratedProfile();
        redirectProfilePart(part);

        assertThrows(IOException.class, this::moveProfile);

        assertProfileUnmoved();
    }

    @Test
    void removesThumbnailCopiesWhenTheSelectorFails() throws IOException {
        createIllustratedProfile();
        blockSelector();

        assertThrows(IOException.class, this::moveProfile);

        assertCoverRolledBack();
    }

    @Test
    void interruptionBeforeMovingTheDatabaseRollsBackStagedThumbnails() throws IOException {
        createIllustratedProfile();
        Path staging = ProfileSwitchJournal.begin(standard, source, selected);
        interruptThumbnailCopy(staging);

        assertInterruptedCopyRemoved(staging);
    }

    @Test
    void interruptionAfterMovingTheDatabaseCompletesThumbnailTransfer() throws IOException {
        createIllustratedProfile();
        ProfileSwitchJournal.begin(standard, source, selected);
        copyThumbnailOnly();
        moveDatabaseOnly();

        assertCoverMoved();
    }

    @Test
    void interruptedCrossVolumeCopyKeepsTheSourceAndBothSetsOfCovers() throws IOException {
        createBothProfiles();
        ProfileSwitchJournal.begin(standard, source, selected);

        assertOriginalStillSelected();
    }

    @Test
    void aRecreatedSourceDoesNotUndoAnAlreadyCommittedSwitch() throws IOException {
        createBothProfiles();
        ProfileSwitchJournal.begin(standard, source, selected);
        ProfileManager.writePointer(standard, selected.getParent());

        assertBothUnchanged();
    }

    @Test
    void inaccessibleOldThumbnailsDoNotBlockTheRecoveredProfile() throws IOException {
        createIllustratedProfile();
        ProfileSwitchJournal.begin(standard, source, selected);
        copyThumbnailOnly();
        moveDatabaseOnly();
        replaceOldThumbnailDirectory();

        assertMovedDespiteCleanupFailure();
    }

    @Test
    void aBusyWriterDefersCleanupWithoutPreventingStartup() throws IOException, SQLException {
        createIllustratedProfile();

        openWhileAnotherReaderWrites();

        assertCleanupRetried();
    }

    @ParameterizedTest(name = "switch to {0}")
    @CsvFileSource(resources = "/storage/sql/incompatible-profiles.csv")
    void incompatibleProfilesCannotReplaceTheCurrentSelection(String name, String change) throws IOException, SQLException {
        createIncompatibleProfile(change);

        assertThrows(IOException.class, this::selectExistingProfile);

        assertOriginalStillSelected();
    }

    @ParameterizedTest(name = "move {0}")
    @CsvFileSource(resources = "/storage/sql/incompatible-profiles.csv")
    void incompatibleSourcesCannotBeMovedOrCheckpointed(String name, String change) throws IOException, SQLException {
        createIncompatibleSource(change);

        assertThrows(IOException.class, this::moveProfile);

        assertNoMoveStarted();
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
