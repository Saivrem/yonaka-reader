package org.dustyroom.support.files;

import org.dustyroom.be.io.StagedFile;
import org.dustyroom.support.TestResources;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

public abstract class StagedWrite {
    @TempDir
    private Path directory;
    private Path target;
    protected final IOException writeFailure = new IOException("write failed");

    protected void writeOriginal() throws IOException {
        target = Files.write(directory.resolve("catalog"), TestResources.bytes("/translations/en-us.json"));
    }

    protected void failDuringReplacement() throws IOException {
        StagedFile.write(target, output -> {
            output.write("partial");
            throw writeFailure;
        }, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    protected void assertOnlyOriginalRemains() throws IOException {
        assertArrayEquals(TestResources.bytes("/translations/en-us.json"), Files.readAllBytes(target));
        try (Stream<Path> files = Files.list(directory)) {
            assertEquals(List.of(target), files.toList());
        }
    }
}
