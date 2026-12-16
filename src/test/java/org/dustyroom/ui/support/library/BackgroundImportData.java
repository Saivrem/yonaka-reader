package org.dustyroom.ui.support.library;

import lombok.Getter;

import java.util.List;

@Getter
final class BackgroundImportData {
    private String root;
    private String series;
    private String page;
    private List<String> archives;
    private String empty;
    private String additional;
    private String secondRoot;
    private String newTitle;
    private String newChapter;
    private List<String> initial;
    private List<String> expanded;
}
