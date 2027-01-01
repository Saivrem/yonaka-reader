package org.dustyroom.be.models.book;

import lombok.experimental.UtilityClass;

import java.io.File;

/**
 * V2 source keys. Ordinary sources retain their absolute path. A chapter uses a tagged pair of
 * the physical path and the exact ZIP entry. A length in UTF-16 units makes delimiters in either
 * name unambiguous. Only the outer path may be used for filesystem operations.
 */
@UtilityClass
public class SourceAddress {
    private static final String PREFIX = "zip:";

    public static String key(String path, String entry) {
        if (entry == null) {
            return path;
        }
        if (path.isEmpty() || entry.isEmpty()) {
            throw new IllegalArgumentException("Missing archive path or chapter entry");
        }
        return PREFIX + path.length() + ":" + path + entry;
    }

    public static String path(String sourceId) {
        if (!sourceId.startsWith(PREFIX)) {
            return sourceId;
        }
        int start = sourceId.indexOf(':', PREFIX.length()) + 1;
        return sourceId.substring(start, entryStart(sourceId, start));
    }

    public static String entry(String sourceId) {
        if (!sourceId.startsWith(PREFIX)) {
            return null;
        }
        int start = sourceId.indexOf(':', PREFIX.length()) + 1;
        return sourceId.substring(entryStart(sourceId, start));
    }

    private static int entryStart(String sourceId, int start) {
        if (start <= PREFIX.length()) {
            throw new IllegalArgumentException("Missing archive path length");
        }
        int length = Integer.parseInt(sourceId, PREFIX.length(), start - 1, 10);
        if (length <= 0 || length >= sourceId.length() - start) {
            throw new IllegalArgumentException("Invalid archive path length");
        }
        return start + length;
    }

    public static String name(String sourceId) {
        String entry = entry(sourceId);
        return entry == null ? new File(sourceId).getName() : entry.substring(entry.lastIndexOf('/') + 1);
    }

    public static String display(String sourceId) {
        String entry = entry(sourceId);
        return entry == null ? sourceId : path(sourceId) + " / " + entry;
    }
}
