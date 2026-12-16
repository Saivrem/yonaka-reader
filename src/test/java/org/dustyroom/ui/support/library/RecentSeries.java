package org.dustyroom.ui.support.library;

import lombok.Getter;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.view.RecentBook;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.dustyroom.support.TestResources.json;

@Getter
public final class RecentSeries {
    private List<BookState> chapters;
    private Map<String, ChapterOwner> owners;
    private String previousTitle;
    private String heading;
    private String detail;
    private String accessibleName;
    private String continueHint;
    private String target;
    private String singleEntry;
    private String originalGroup;
    private String renamedGroup;
    private List<String> entries;
    private List<String> targets;

    public static RecentSeries load() {
        return json("/ui/recent-series.json", RecentSeries.class);
    }

    public RecentBook original() {
        Map<String, ChapterOwner> initial = new HashMap<>();
        owners.forEach((path, owner) -> initial.put(path,
                new ChapterOwner(owner.getId(), previousTitle, owner.getChapter())));
        return new RecentBook(chapters.getFirst(), true, null, chapters, initial);
    }

    public RecentBook renamed() {
        return new RecentBook(chapters.getFirst(), true, null, chapters, owners);
    }

    public RecentBook oneChapter() {
        BookState first = chapters.getFirst();
        String path = first.getSourceId();
        return new RecentBook(first, true, null, List.of(first), Map.of(path, owners.get(path)));
    }
}
