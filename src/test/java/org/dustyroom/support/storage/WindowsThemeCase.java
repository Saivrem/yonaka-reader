package org.dustyroom.support.storage;

import lombok.Getter;
import org.dustyroom.be.models.state.ViewerTheme;

import java.util.Optional;

import static org.dustyroom.support.TestResources.json;

public final class WindowsThemeCase {
    private String name;
    @Getter
    private String output;
    private ViewerTheme expected;

    public static WindowsThemeCase[] registryResponses() {
        return json("/storage/settings/windows.json", WindowsThemeCase[].class);
    }

    public Optional<ViewerTheme> expectedTheme() {
        return Optional.ofNullable(expected);
    }

    @Override
    public String toString() {
        return name;
    }
}
