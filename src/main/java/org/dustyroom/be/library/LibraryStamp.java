package org.dustyroom.be.library;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.utils.FileUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Cheap evidence of a change. Never used to establish identity on its own. */
@UtilityClass
public class LibraryStamp {
    public static String of(Path source) {
        try {
            BasicFileAttributes attributes = Files.readAttributes(source, BasicFileAttributes.class, NOFOLLOW_LINKS);
            if (attributes.isRegularFile()) {
                return attributes.size() + ":" + attributes.lastModifiedTime().toMillis();
            }
            if (attributes.isDirectory()) {
                return imageLayout(source);
            }
        } catch (IOException | UncheckedIOException | SecurityException ignored) {
            // A failed stat cannot justify a cache hit or a destructive change.
        }
        return null;
    }

    private static String imageLayout(Path directory) throws IOException {
        List<Path> images;
        try (Stream<Path> files = Files.list(directory)) {
            images = files
                    .filter(file -> FileUtils.isImage.test(file.toFile()))
                    .sorted()
                    .toList();
        }
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
        for (Path file : images) {
            digest.update(file.getFileName().toString().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update(Long.toString(Files.size(file)).getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
