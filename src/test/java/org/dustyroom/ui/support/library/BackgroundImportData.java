package org.dustyroom.ui.support.library;

import lombok.Getter;
import org.dustyroom.be.models.state.BookState;

import java.util.List;
import java.util.Map;

@Getter
final class BackgroundImportData {
    private String root;
    private String series;
    private String renamed;
    private BookState progress;
    private String page;
    private List<String> archives;
    private String empty;
    private String differentFormat;
    private String additional;
    private String secondRoot;
    private String newTitle;
    private String newChapter;
    private List<String> initial;
    private List<String> expanded;
    private String shelf;
    private String otherSpelling;
    private String novel;
    private String volume;
    private String bonus;
    private String standalone;
    private String sibling;
    private List<String> expandedVolume;
    private List<String> expandedNovel;
    private List<String> readVolumes;
    private Map<String, List<List<String>>> recentCards;
    private Map<String, BackgroundImportReport> reports;
}
