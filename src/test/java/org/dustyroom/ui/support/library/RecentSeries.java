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
    private String thumbnailId;
    private String replacementThumbnailId;
    private String directThumbnailId;
    private String previousTitle;
    private String heading;
    private String detail;
    private String accessibleName;
    private String continueHint;
    private ReadingTarget target;
    private BookState direct;
    private ReadingTarget directTarget;
    private String directHeading;
    private String removeShelf;
    private String singleEntry;
    private String originalGroup;
    private String renamedGroup;
    private List<String> entries;
    private List<String> chapterHints;
    private List<BookSelection> selections;
    private List<BookState> external;
    private Map<ReadingTarget, ChapterOwner> externalOwners;
    private BookState library;
    private Map<ReadingTarget, ChapterOwner> libraryOwners;
    private Map<String, String> externalGroup;
    private Map<String, String> libraryEntry;
    private Map<String, List<String>> contextEntries;
    private Map<String, List<String>> externalHints;
    private Map<String, String> libraryHint;
    private List<BookSelection> contextSelections;
    private String cardTitle;
    private Map<String, List<String>> sourceLabels;
    private Map<String, List<String>> accessibleTitles;
    private List<String> sharedDetails;
    private List<String> clearCards;
    private List<List<BookSelection>> cardSelections;

    public static Set<String> languages() {
        return load().getContextEntries().keySet();
    }

    public static RecentSeries load() {
        return json("/ui/recent-series.json", RecentSeries.class);
    }

    public List<RecentBook> sameFolder() {
        return List.of(new RecentBook(external, externalOwners, false, true, null),
                new RecentBook(List.of(library), libraryOwners, false, true, null));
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
        return card(chapters);
    }

    public RecentBook oneChapter() {
        return card(List.of(chapters.getFirst()));
    }

    public List<RecentBook> samePath() {
        return List.of(oneChapter(), new RecentBook(List.of(direct), Map.of(), false, true, null));
    }

    private RecentBook card(List<BookState> states) {
        Map<ReadingTarget, ChapterOwner> labels = new HashMap<>();
        for (BookState state : states) {
            labels.put(state.getTarget(), owners.get(state.getTarget().getSourceId()));
        }
        return new RecentBook(states, labels, false, true, null);
    }
}
