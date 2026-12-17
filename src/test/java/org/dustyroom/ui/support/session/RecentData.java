package org.dustyroom.ui.support.session;

import lombok.Getter;
import org.dustyroom.be.models.state.BookState;

import java.util.List;

@Getter
final class RecentData {
    private String missing;
    private String broken;
    private String progress;
    private String title;
    private String shelfLabel;
    private String directLabel;
    private String directHeading;
    private String replacement;
    private String firstPage;
    private String book;
    private List<String> sources;
    private List<String> files;
    private List<String> latest;
    private List<List<String>> groupedLabels;
    private String read;
    private List<String> pages;
    private BookState chapter;
    private BookState position;
}
