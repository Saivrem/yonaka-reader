package org.dustyroom.support.files;

import org.dustyroom.support.LanguageFixture;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Map;

public abstract class PlatformFolders extends LanguageFixture {
    @TempDir
    protected Path root;

    protected String home() {
        return root.resolve("home").toString();
    }

    protected Map<String, String> environment(String variable, String value) {
        if (variable == null) {
            return Map.of();
        }
        String path = value.equals("relative") ? value : root.resolve(value).toString();
        return Map.of(variable, path);
    }
}
