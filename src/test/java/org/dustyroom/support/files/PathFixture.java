package org.dustyroom.support.files;

import org.dustyroom.support.TestResources;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.provider.Arguments;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

public abstract class PathFixture {
    @TempDir
    protected Path directory;

    protected static Stream<Arguments> missingPaths() {
        return Arrays.stream(TestResources.json("/files/missing.json", String[][].class))
                     .map(pair -> Arguments.of(pair[0], pair[1]));
    }

    protected File entry(String name, boolean folder) throws IOException {
        Path path = directory.resolve(name);
        if (folder) {
            return Files.createDirectory(path).toFile();
        }
        return Files.createFile(path).toFile();
    }

    protected void createFiles() throws IOException {
        for (String name : TestResources.text("/files/names.txt").lines().toList()) {
            Files.createFile(directory.resolve(name));
        }
    }

    protected List<String> expectedNames() {
        return TestResources.text("/files/sorted.txt").lines().toList();
    }

    protected List<String> names(List<File> files) {
        return files
                .stream()
                .map(File::getName)
                .toList();
    }
}
