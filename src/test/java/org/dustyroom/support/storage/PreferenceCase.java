package org.dustyroom.support.storage;

import lombok.Getter;
import org.dustyroom.be.models.state.ReaderSettings;

import java.util.Map;

import static org.dustyroom.support.TestResources.json;

@Getter
public final class PreferenceCase {
    private Map<String, String> values;
    private ReaderSettings expected;

    public static PreferenceCase themeAndScale() {
        return json("/storage/settings/theme-and-scale.json", PreferenceCase.class);
    }
}
