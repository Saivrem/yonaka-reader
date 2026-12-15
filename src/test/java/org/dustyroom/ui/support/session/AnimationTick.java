package org.dustyroom.ui.support.session;

import lombok.Value;

@Value
final class AnimationTick {
    int millis;
    int frame;
    Integer readsBefore;
    Integer readsAfter;
}
