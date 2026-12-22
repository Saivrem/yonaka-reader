package org.dustyroom.be.settings;

import org.apache.commons.lang3.EnumUtils;
import lombok.experimental.UtilityClass;
import org.dustyroom.be.library.CoverKeywords;
import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.state.FitMode;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.VolumeBoundary;
import org.dustyroom.be.models.state.ThemeMode;
import org.dustyroom.be.models.state.ViewerTheme;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

@UtilityClass
public class SettingsCodec {
    public static final String COVER_KEYWORDS = "cover_keywords";

    public static CoverKeywords decodeCoverKeywords(String text) {
        return text == null ? CoverKeywords.DEFAULTS : CoverKeywords.fromText(text);
    }

    public static ReaderSettings decode(Map<String, String> values) {
        ReaderSettings defaults = ReaderSettings.defaults();
        ViewerTheme theme = EnumUtils.getEnum(ViewerTheme.class, values.get("theme"));
        ThemeMode themeMode = EnumUtils.getEnum(ThemeMode.class, values.get("theme_mode"));
        if (theme == null) {
            themeMode = Objects.requireNonNullElse(themeMode, defaults.getThemeMode());
            theme = themeMode.resolve(defaults.getTheme());
        }

        FitMode fit = EnumUtils.getEnum(FitMode.class, values.get("fit_mode"), defaults.getFitMode());
        double zoom = defaults.getZoom();
        try {
            double parsed = Double.parseDouble(values.getOrDefault("zoom", "1"));
            if (Double.isFinite(parsed) && parsed >= 0.05 && parsed <= 20) {
                zoom = parsed;
            }
        } catch (NumberFormatException ignored) {
            // Preserve other valid settings.
        }
        Map<String, String> shortcuts = new HashMap<>();
        values.forEach((key, value) -> {
            if (key.startsWith("shortcut.")) {
                shortcuts.put(key.substring("shortcut.".length()), value);
            }
        });
        return new ReaderSettings(theme, fit, zoom, values.getOrDefault("last_directory", ""),
                !"false".equals(values.get("thumbnails_visible")), !"false".equals(values.get("group_recent_by_folder")),
                themeMode,
                EnumUtils.getEnum(ReadingMode.class, values.get("default_reading_mode"), ReadingMode.MANGA),
                "true".equals(values.get("default_two_page")),
                EnumUtils.getEnum(FitMode.class, values.get("default_fit_mode"), fit),
                values.getOrDefault("library_directory", ""),
                EnumUtils.getEnum(VolumeBoundary.class, values.get("volume_boundary"), defaults.getVolumeBoundary()),
                "true".equals(values.get("wrap_volumes")), shortcuts, values.getOrDefault("language", "en-US"),
                decodeCoverKeywords(values.get(COVER_KEYWORDS)));
    }

    public static Map<String, String> encode(ReaderSettings settings) {
        Map<String, String> values = new HashMap<>(Map.ofEntries(
                Map.entry("volume_boundary", settings.getVolumeBoundary().name()),
                Map.entry("wrap_volumes", Boolean.toString(settings.isWrapVolumes())),
                Map.entry("language", settings.getLanguage()),
                Map.entry("theme", settings.getTheme().name()),
                Map.entry("fit_mode", settings.getFitMode().name()),
                Map.entry("zoom", Double.toString(settings.getZoom())),
                Map.entry("last_directory", settings.getLastDirectory()),
                Map.entry("thumbnails_visible", Boolean.toString(settings.isThumbnailsVisible())),
                Map.entry("group_recent_by_folder", Boolean.toString(settings.isGroupRecentByFolder())),
                Map.entry("theme_mode", settings.getThemeMode().name()),
                Map.entry("default_reading_mode", settings.getDefaultReadingMode().name()),
                Map.entry("default_two_page", Boolean.toString(settings.isDefaultTwoPageMode())),
                Map.entry("default_fit_mode", settings.getDefaultFitMode().name()),
                Map.entry(COVER_KEYWORDS, settings.getCoverKeywords().asText()),
                Map.entry("library_directory", settings.getLibraryDirectory())));
        settings.getShortcuts().forEach((key, value) -> values.put("shortcut." + key, value));
        return values;
    }

}
