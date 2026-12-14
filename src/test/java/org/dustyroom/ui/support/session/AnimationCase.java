package org.dustyroom.ui.support.session;

import lombok.Getter;

import java.util.List;

@Getter
final class AnimationCase {
    private String name;
    private List<Integer> frames;
    private int delayMillis;
    private int loops;
    private boolean blocked;
    private String decodeError;
    private int buffered;
    private List<AnimationTick> ticks;
    private int finishedAt;
    private AnimationTick retained;
    private int passes;
    private List<String> errors;
}
