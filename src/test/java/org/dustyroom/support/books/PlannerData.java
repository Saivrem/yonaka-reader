package org.dustyroom.support.books;

import lombok.Getter;
import org.dustyroom.be.models.book.PageShape;

import java.util.List;
import java.util.Map;

@Getter
final class PlannerData {
    private String book;
    private List<String> pages;
    private Map<String, PageShape> shapes;
    private Map<String, List<String>> lookups;
    private int selectedPortrait;
    private int pairAnchor;
}
