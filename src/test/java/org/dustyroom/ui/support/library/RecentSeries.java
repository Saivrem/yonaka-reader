package org.dustyroom.ui.support.library;

import lombok.Getter;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.view.RecentBook;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
    private ReadingTarget target;
    private BookState direct;
    private ReadingTarget directTarget;
    private String directHeading;
    private String shelfHeading;
    private String removeShelf;
    private String singleEntry;
    private String originalGroup;
    private String renamedGroup;
    private List<String> entries;
    private List<BookSelection> selections;
    private List<BookState> contexts;
    private Map<ReadingTarget, ChapterOwner> contextOwners;
    private Map<String, List<String>> contextEntries;
    private List<BookSelection> contextSelections;

    public static Set<String> languages() {
        return load().getContextEntries().keySet();
    }

    public static RecentSeries load() {
        return json("/ui/recent-series.json", RecentSeries.class);
    }

    public RecentBook sharedFolder() {
        return new RecentBook(contexts, contextOwners, true, true, null);
    }

    public RecentBook original() {
        Map<ReadingTarget, ChapterOwner> initial = new HashMap<>();
        for (BookState state : chapters) {
            ChapterOwner owner = owners.get(state.getTarget().getSourceId());
            initial.put(state.getTarget(), new ChapterOwner(owner.getWorkId(), null, previousTitle,
                    owner.getChapter(), owner.getWorkRoot()));
        }
        return new RecentBook(chapters, initial, false, true, null);
    }

    public RecentBook renamed() {
        return card(chapters, false);
    }

    public RecentBook oneChapter() {
        return card(List.of(chapters.getFirst()), false);
    }

    public List<RecentBook> samePath() {
        return List.of(card(List.of(chapters.getFirst()), true), new RecentBook(List.of(direct), Map.of(), false, true, null));
    }

    private RecentBook card(List<BookState> states, boolean alsoDirect) {
        Map<ReadingTarget, ChapterOwner> labels = new HashMap<>();
        for (BookState state : states) {
            labels.put(state.getTarget(), owners.get(state.getTarget().getSourceId()));
        }
        return new RecentBook(states, labels, alsoDirect, true, null);
    }
}
