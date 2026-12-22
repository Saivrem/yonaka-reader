package org.dustyroom.ui.support.library;

import lombok.Getter;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.ui.components.ReaderIcon;
import org.dustyroom.ui.components.ReaderIconKind;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.AbstractButton;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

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
    private Map<String, List<String>> cardTitles;
    private List<String> clearCards;
    private List<List<BookSelection>> cardSelections;

    public static Set<String> languages() {
        return load().getContextEntries().keySet();
    }

    public static RecentSeries load() {
        return json("/ui/recent-series.json", RecentSeries.class);
    }

    public static void checkOpening(AbstractButton control, ReaderIconKind kind, String hint) {
        String title = control.getText();
        assertEquals(kind, assertInstanceOf(ReaderIcon.class, control.getIcon(), title).kind(), title);
        assertEquals(hint, control.getToolTipText(), title);
    }

    public List<RecentBook> splitFolder() {
        return List.of(new RecentBook(external, externalOwners, true, true, true, null),
                new RecentBook(List.of(library), libraryOwners, true, true, true, null));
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
