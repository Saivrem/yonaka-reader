package org.dustyroom.ui.support.library;

import lombok.Getter;

import java.awt.Dimension;
import java.util.List;

@Getter
public final class ShelfData {
    private Dimension viewport;
    private int count;
    private int earlierTitles;
    private List<Integer> initial;
    private List<Integer> bottom;
    private String lastThumbnail;
    private String replacement;
}
