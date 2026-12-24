package org.dustyroom.ui.support.motion;

import lombok.Getter;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.awt.Point;
import java.util.List;
import java.util.Map;

@Getter
final class PageData {
    private Dimension viewport;
    private Dimension refinedSize;
    private Map<String, Dimension> pages;
    private List<MotionStep> resizes;
    private List<MotionStep> swipes;
    private List<Boolean> turns;
    private List<MotionStep> zoom;
    private Point start;
    private Point pointer;
    private MotionStep manualResize;
    private Point beforeReplacement;
    private MotionStep pageZoom;
    private List<MotionStep> pan;
    private MotionStep center;
    private MotionStep bottomSwipe;
    private List<MotionStep> drag;

    BufferedImage page(String name) {
        Dimension size = pages.get(name);
        return new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_RGB);
    }
}
