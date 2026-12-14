package org.dustyroom.support.books;

import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.book.PictureMetadata;
import org.dustyroom.ui.navigation.SpreadPlanner;

import java.util.ArrayList;
import java.util.List;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

public abstract class PlannerFixture {
    protected final SpreadPlanner planner = new SpreadPlanner();
    private final PlannerData data = json("/books/planner.json", PlannerData.class);
    protected final List<PageRef> pages = data.getPages()
            .stream()
            .map(name -> new PageRef(new PageKey(data.getBook(), name), new PictureMetadata(name, data.getBook(), null)))
            .toList();
    private final List<String> lookups = new ArrayList<>();

    protected PageShape shape(PageRef page) {
        String name = page.getKey().pageId();
        assertSame(pages.get(data.getPages().indexOf(name)), page);
        lookups.add(name);
        return data.getShapes().get(name);
    }

    protected int selectedPortrait() {
        return data.getSelectedPortrait();
    }

    protected int pairAnchor() {
        return data.getPairAnchor();
    }

    protected void expectLookups(String name) {
        assertEquals(data.getLookups().get(name), lookups, name);
    }
}
