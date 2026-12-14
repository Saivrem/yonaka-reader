package org.dustyroom.ui.support.motion;

import lombok.Getter;

import java.awt.Point;

@Getter
public final class MotionStep {
    private Point pointer;
    private double rotation;
    private int count = 1;
    private boolean horizontal;
    private Point position;
    private double scale = 1;
    private double factor;
}
