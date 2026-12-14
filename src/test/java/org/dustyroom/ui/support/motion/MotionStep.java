package org.dustyroom.ui.support.motion;

import lombok.Getter;

import java.awt.Dimension;
import java.awt.Point;

@Getter
final class MotionStep {
    private Dimension size;
    private Dimension preferred;
    private long time;
    private Point pointer;
    private double rotation;
    private Integer wheelRotation;
    private int count = 1;
    private boolean horizontal;
    private Point position;
    private double scale = 1;
    private double factor;

    public int getWheelRotation() {
        return wheelRotation == null ? (int) rotation : wheelRotation;
    }
}
