package org.dustyroom.ui.support.session;

import lombok.Getter;
import org.dustyroom.be.models.direction.ReadingMode;

import java.util.List;

@Getter
public final class SpreadCase {
    private String name;
    private String book;
    private ReadingMode mode;
    private List<Integer> lastPair;
}
