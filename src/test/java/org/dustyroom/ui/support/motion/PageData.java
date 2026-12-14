package org.dustyroom.ui.support.motion;

import lombok.Getter;

import java.awt.Dimension;
import java.awt.Point;
import java.util.List;
import java.util.Map;

@Getter
final class PageData {
    private Dimension viewport;
    private Map<String, Dimension> pages;
    private List<MotionStep> resizes;
    private List<MotionStep> swipes;
    private List<Boolean> turns;
    private List<MotionStep> zoom;
    private Point start;
    private Point pointer;
    private Point pan;
    private List<MotionStep> drag;
}
