package org.dustyroom.ui.support.session;

import lombok.Getter;
import org.dustyroom.be.models.state.BookState;

import java.util.List;
import java.util.Map;

import static org.dustyroom.support.TestResources.json;

@Getter
final class RecentData {
    private String missing;
    private String broken;
    private String progress;
    private String title;
    private String directLabel;
    private String replacement;
    private String firstPage;
    private String book;
    private List<String> sources;
    private List<String> files;
    private List<String> latest;
    private List<String> groupedLabels;
    private List<String> fileLabels;
    private List<String> shelfLabels;
    private List<String> nestedShelfLabels;
    private List<String> contextLabels;
    private List<String> sharedFileLabels;
    private List<String> sharedFolderLabels;
    private List<String> newerFolders;
    private List<String> visibleFolders;
    private List<String> nestedContexts;
    private String replacementTitle;
    private List<String> reusedPathLabels;
    private String read;
    private List<String> pages;
    private Map<String, String> firstVolumePages;
    private Map<String, String> seriesImages;
    private String seriesCover;
    private String firstVolumeCover;
    private List<String> contextCovers;
    private BookState chapter;
    private BookState position;
    private BookState folder;

    static RecentData load() {
        return json("/session/recent.json", RecentData.class);
    }
}
