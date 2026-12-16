package org.dustyroom.support.storage;

import lombok.Getter;
import org.dustyroom.be.models.state.ReaderSettings;

import java.util.Map;

import static org.dustyroom.support.TestResources.json;

public final class PreferenceCase {
    private String name;
    @Getter
    private Map<String, String> values;
    private String expected;

    public static PreferenceCase[] profiles() {
        return json("/storage/settings/theme-and-scale.json", PreferenceCase[].class);
    }

    public ReaderSettings getExpected() {
        return json("/storage/settings/" + expected + ".json", ReaderSettings.class);
    }

    @Override
    public String toString() {
        return name;
    }
}
