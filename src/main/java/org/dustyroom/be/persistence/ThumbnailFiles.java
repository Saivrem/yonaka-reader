package org.dustyroom.be.persistence;

import org.dustyroom.be.io.ImageDecoder;

import javax.imageio.ImageIO;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Set;
import java.util.regex.Pattern;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.CREATE_NEW;

/** Only Reader's own UUID-named PNG files in the active profile are managed here. */
public final class ThumbnailFiles {
    private static final Pattern ID = Pattern.compile("[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}");
    private static final String EXTENSION = ".png";
    private static final System.Logger LOG = System.getLogger(ThumbnailFiles.class.getName());
    private final Path folder;

    ThumbnailFiles(Path database) {
        folder = directory(database);
    }

    public static Path directory(Path database) {
        return database.resolveSibling("thumbs");
    }

    public static boolean isThumbnail(Path file) {
        String name = file.getFileName().toString();
        return name.endsWith(EXTENSION) && ID.matcher(idOf(name)).matches() && Files.isRegularFile(file, NOFOLLOW_LINKS);
    }

    private static String idOf(String name) {
        return name.substring(0, name.length() - EXTENSION.length());
    }

    boolean available() {
        return Files.isDirectory(folder, NOFOLLOW_LINKS);
    }

    private boolean contains(String id) {
        return id != null && ID.matcher(id).matches() && available()
                && Files.isRegularFile(folder.resolve(id + EXTENSION), NOFOLLOW_LINKS);
    }

    /** Missing or empty artwork can be recreated. An unreadable custom cover must be left intact. */
    boolean needsGeneration(String id) {
        if (id == null) {
            return true;
        }
        if (!ID.matcher(id).matches()) {
            return false;
        }
        if (!available()) {
            return Files.notExists(folder, NOFOLLOW_LINKS);
        }
        try {
            BasicFileAttributes file = Files.readAttributes(folder.resolve(id + EXTENSION),
                    BasicFileAttributes.class, NOFOLLOW_LINKS);
            return file.isRegularFile() && file.size() == 0;
        } catch (NoSuchFileException missing) {
            return true;
        } catch (IOException unavailable) {
            return false;
        }
    }

    BufferedImage read(String id) {
        if (!contains(id)) {
            return null;
        }
        try (SeekableByteChannel file = Files.newByteChannel(folder.resolve(id + EXTENSION), NOFOLLOW_LINKS);
             ImageInputStream input = ImageDecoder.openStream(Channels.newInputStream(file), file.size())) {
            return ImageDecoder.read(input);
        } catch (IOException | RuntimeException failure) {
            LOG.log(System.Logger.Level.WARNING, "Cannot read thumbnail " + id, failure);
            return null;
        }
    }

    static byte[] encode(BufferedImage image) throws IOException {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(png)) {
            if (!ImageIO.write(image, "png", output)) {
                throw new IOException("No PNG writer");
            }
        }
        return png.toByteArray();
    }

    /** Called under the database writer lock, before the new UUID becomes visible. */
    void write(String id, byte[] png) throws IOException {
        Files.createDirectories(folder);
        if (!available()) {
            throw new IOException("Unsafe thumbnail directory");
        }
        Files.write(folder.resolve(id + EXTENSION), png, CREATE_NEW, NOFOLLOW_LINKS);
    }

    void remove(String id) {
        if (contains(id)) {
            delete(folder.resolve(id + EXTENSION));
        }
    }

    void retain(Set<String> referenced) {
        if (!available()) {
            return;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*" + EXTENSION)) {
            for (Path file : files) {
                if (isThumbnail(file) && !referenced.contains(idOf(file.getFileName().toString()))) {
                    delete(file);
                }
            }
        } catch (IOException | DirectoryIteratorException failure) {
            LOG.log(System.Logger.Level.WARNING, "Cannot inspect thumbnails", failure);
        }
    }

    private static void delete(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException failure) {
            // The next startup retries any orphan left by a crash, a lock or a read-only folder.
            LOG.log(System.Logger.Level.WARNING, "Cannot remove thumbnail " + file.getFileName(), failure);
        }
    }
}
