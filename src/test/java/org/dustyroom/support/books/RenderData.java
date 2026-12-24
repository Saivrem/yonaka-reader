package org.dustyroom.support.books;

import lombok.Getter;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.List;
import java.util.Map;

@Getter
final class RenderData {
    private Map<String, Dimension> pages;
    private Map<String, Integer> colors;
    private Map<String, List<Rectangle>> layout;
    private Dimension spread;
    private double zoom;
    private int density;
    private Dimension physicalSize;
    private List<Integer> spreadColors;
    private Dimension transparent;
    private Dimension preview;
    private int grayMin;
    private int grayMax;
}
