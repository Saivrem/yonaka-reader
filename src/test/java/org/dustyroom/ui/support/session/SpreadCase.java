package org.dustyroom.ui.support.session;

import lombok.Getter;
import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.support.storage.SpreadSnapshot;

import java.util.Map;

@Getter
public final class SpreadCase {
    private String name;
    private String book;
    private ReadingMode mode;
    private Map<String, SpreadSnapshot> expected;
}
