package org.dustyroom.be.settings;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.io.StagedFile;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import java.util.UUID;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/**
 * Metadata for completing an explicitly requested move after an interrupted shutdown.
 */
@UtilityClass
class ProfileSwitchJournal {
    static Path file(Path standardDirectory) {
        return standardDirectory.resolve("reader-v2-switch.properties");
    }

    static Path begin(Path standardDirectory, Path source, Path target) throws IOException {
        Files.createDirectories(standardDirectory);
        if (Files.exists(file(standardDirectory))) {
            throw new IOException(I18n.text("profile.recoveryRequired"));
        }
        UUID transfer = UUID.randomUUID();
        Properties properties = new Properties();
        properties.setProperty("transfer", transfer.toString());
        properties.setProperty("source", source.toAbsolutePath().normalize().toString());
        properties.setProperty("target", target.toAbsolutePath().normalize().toString());
        StagedFile.write(file(standardDirectory),
                output -> properties.store(output, "Pending user-requested profile move; not a database backup"),
                StandardCopyOption.ATOMIC_MOVE);
        return staging(target, transfer);
    }

    private static Path staging(Path target, UUID transfer) {
        return target.resolveSibling(".reader-v2-" + transfer + ".tmp");
    }

    static void finish(Path standardDirectory, Path inactive, Path active, Path staging) throws IOException {
        // Never remove files from a folder now owned by another database.
        if (!Files.notExists(inactive, NOFOLLOW_LINKS)) {
            throw new IOException(I18n.text("profile.targetChanged"));
        }
        Files.deleteIfExists(staging);
        ProfileThumbnails.discardCopies(inactive, active);
        Files.delete(file(standardDirectory));
    }

    static void recover(Path standardDirectory) throws IOException {
        Path journal = file(standardDirectory);
        if (!Files.exists(journal)) {
            return;
        }
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(journal, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        Path source = Path.of(properties.getProperty("source"));
        Path target = Path.of(properties.getProperty("target"));
        if (!source.isAbsolute() || !target.isAbsolute()
                || !source.endsWith(ProfileManager.DATABASE_NAME) || !target.endsWith(ProfileManager.DATABASE_NAME)) {
            throw new IOException(I18n.text("errors.invalid_pending_profile_switch"));
        }
        Path staging = staging(target, UUID.fromString(properties.getProperty("transfer")));
        if (Files.isRegularFile(source, NOFOLLOW_LINKS)) {
            finish(standardDirectory, target, source, staging);
            return;
        }
        if (!Files.isRegularFile(target, NOFOLLOW_LINKS)) {
            throw new IOException(I18n.text("profile.recoveryFailed"));
        }
        ProfileManager.writePointer(standardDirectory, target.getParent());
        finish(standardDirectory, source, target, staging);
    }
}
