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
    private List<Integer> ticks;
    private List<Integer> expected;
    private List<String> errors;
}
