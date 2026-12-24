package org.dustyroom.ui.support.thumbnails;

import lombok.Getter;
import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PictureMetadata;

import java.awt.Dimension;
import java.io.File;
import java.util.List;
import java.util.stream.IntStream;

@Getter
final class ThumbnailData {
    private int pageCount;
    private Dimension smallPreview;
    private Dimension smallPage;
    private Dimension largePreview;
    private Dimension largePage;
    private Dimension sidebar;
    private Dimension workspace;
    private Dimension narrow;
    private List<Integer> initial;
    private List<Integer> afterSecond;
    private int margin;
    private List<Integer> prefetch;
    private int middlePage;
    private int fullscreenPage;
    private int partialScroll;
    private int unitIncrement;
    private int enterIndex;
    private List<Integer> afterEnter;
    private int clickIndex;
    private List<Integer> afterClick;

    List<PageRef> pages(String source) {
        return IntStream.range(0, pageCount)
                .mapToObj(index -> "page" + index)
                .map(name -> new PageRef(new PageKey(source, name), new PictureMetadata(name, source, new File(source))))
                .toList();
    }
}
