package org.dustyroom.ui.support.session;

import lombok.Getter;
import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.state.BookState;
import org.junit.jupiter.api.Named;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;

public final class RecentGroupCase {
    @Getter
    private String name;
    @Getter
    private boolean grouped;
    private List<String> history;
    private List<List<String>> expected;

    public static Stream<Named<RecentGroupCase>> cases() {
        return Arrays.stream(json("/session/groups.json", RecentGroupCase[].class))
                     .map(example -> Named.of(example.getName(), example));
    }

    public List<BookState> books() {
        return chapterList(history);
    }

    public void expectGroups(List<List<BookState>> cards) {
        List<List<BookState>> groups = expected
                .stream()
                .map(RecentGroupCase::chapterList)
                .toList();
        assertEquals(groups, cards, name);
    }

    private static List<BookState> chapterList(List<String> chapters) {
        return chapters
                .stream()
                .map(RecentGroupCase::book)
                .toList();
    }

    private static BookState book(String path) {
        return new BookState(Path.of(path).toString(), "page", 2, 10, false, ReadingMode.MANGA);
    }
}
