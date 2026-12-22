package org.dustyroom.ui.support.session;

import lombok.Getter;
import org.dustyroom.be.models.state.BookState;

import java.util.List;
import java.util.Map;

@Getter
final class SeriesNavigationData {
    private String library;
    private String work;
    private String cover;
    private List<String> flat;
    private List<String> chapterOrder;
    private String unlisted;
    private String supplement;
    private String emptyVolume;
    private Map<String, String> chapters;
    private Map<String, List<String>> mixed;
    private Map<String, String> spreadSamples;
    private Map<String, String> previewCovers;
    private Map<String, String> secondVolumePages;
    private BookState preview;
    private String[] savedPages;
    private BookState saved;
}
