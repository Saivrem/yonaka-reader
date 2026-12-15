package org.dustyroom.support.books;

import java.util.List;
import java.util.Map;

final class PageSequences {
    private Map<String, List<PageMetadata>> expected;

    List<PageMetadata> sequence(String name) {
        return expected.get(name);
    }
}
