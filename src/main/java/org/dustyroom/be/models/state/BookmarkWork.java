package org.dustyroom.be.models.state;

import lombok.Value;

import java.nio.file.Path;
import java.util.regex.Pattern;

@Value
public class BookmarkWork {
    String path;
    String title;
    String chapter;

    private static final Pattern CHAPTER = Pattern.compile(
            "(?iu)(?:^|[\\s._-])(?:ch(?:apter)?|vol(?:ume)?|глава|том)[\\s._-]*\\d|^\\d+(?:[._-]\\d+)*$|第\\d+[話巻]");

    public static BookmarkWork fromSource(String sourceId, boolean directory) {
        Path source = Path.of(sourceId);
        String name = source.getFileName() == null ? sourceId : source.getFileName().toString();
        int extension = name.lastIndexOf('.');
        if (!directory && extension > 0) {
            name = name.substring(0, extension);
        }
        Path parent = source.getParent();
        if (parent != null && parent.getFileName() != null && CHAPTER.matcher(name).find()) {
            return new BookmarkWork(parent.toString(), parent.getFileName().toString(), name);
        }
        return new BookmarkWork(sourceId, name, name);
    }

    public String defaultName(int page) {
        if (title.equals(chapter)) {
            return "%s-%d".formatted(title, page);
        }
        return "%s-%s-%d".formatted(title, chapter, page);
    }
}
