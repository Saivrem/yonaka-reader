package org.dustyroom.ui.support.motion;

import lombok.Getter;

import java.awt.Dimension;
import java.awt.Point;
import java.util.List;
import java.util.Map;

@Getter
final class MotionData {
    private Dimension viewport;
    private Point start;
    private Point pointer;
    private Map<String, List<MotionStep>> zoom;
    private List<MotionStep> pinch;
    private MotionStep wheelBeforeShift;
    private Point viewportShift;
    private MotionStep pinchAfterShift;
    private MotionStep beforeScroll;
    private MotionStep scroll;
    private MotionStep afterScroll;
    private List<MotionStep> pan;
    private List<MotionStep> drag;
    private List<MotionStep> center;
    private MotionStep margin;
    private double marginScale;
}
