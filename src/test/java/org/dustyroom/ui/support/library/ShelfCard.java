package org.dustyroom.ui.support.library;

import lombok.Getter;
import org.dustyroom.ui.components.BookCard;

public final class ShelfCard extends BookCard {
    @Getter
    private final int workId;

    public ShelfCard(String id) {
        super(id, () -> {});
        workId = Integer.parseInt(id);
    }
}
