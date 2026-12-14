package org.dustyroom.ui.support.files;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.utils.Constants;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.utils.PlatformUi;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;
import javax.swing.SwingUtilities;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;

@UtilityClass
public class PlatformFiles {
    public static void checkFinderRequest(String input, String expected) {
        List<File> requests = input == null ? List.of() : Stream.of(input.split("\\|"))
                .map(File::new)
                .toList();
        List<File> opened = new ArrayList<>();
        List<Boolean> eventThread = new ArrayList<>();
        PlatformUi.openFiles(requests, file -> {
            eventThread.add(SwingUtilities.isEventDispatchThread());
            opened.add(file);
        });

        Edt.run(() -> {
            assertEquals(expected == null ? List.of() : List.of(new File(expected)), opened);
            assertEquals(expected == null ? List.of() : List.of(true), eventThread);
        });
    }

    public static void checkMacAssociations() throws IOException {
        List<String> expected = List.of(json("/ui/extensions.json", String[].class));
        List<String> supported = Arrays.stream(Constants.SUPPORTED_FORMATS)
                .sorted()
                .toList();
        assertEquals(expected, supported, "Supported formats");
        assertEquals(expected, macAssociations(), "macOS file associations");
    }

    private static List<String> macAssociations() throws IOException {
        List<String> extensions = new ArrayList<>();
        try (Stream<Path> paths = Files.list(Path.of("packaging/macos/associations"))) {
            for (Path path : paths.toList()) {
                Properties properties = new Properties();
                try (InputStream stream = Files.newInputStream(path)) {
                    properties.load(stream);
                }
                extensions.add(properties.getProperty("extension"));
            }
        }
        extensions.sort(null);
        return extensions;
    }
}
