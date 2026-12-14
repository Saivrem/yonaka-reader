package org.dustyroom.support.models;

import lombok.Getter;
import org.dustyroom.be.models.book.PageShape;

@Getter
public final class PageExample {
    private PageShape portrait;
    private int newWidth;
    private int invalidHeight;
    private PageShape expected;
}
