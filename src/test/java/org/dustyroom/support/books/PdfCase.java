package org.dustyroom.support.books;

import lombok.Getter;

import java.util.List;

@Getter
final class PdfCase {
    private int scanSize;
    private int[][] scanPixels;
    private int firstPageColor;
    private int secondPageColor;
    private int previewWidth;
    private int previewHeight;
    private List<Integer> previewSize;
    private List<Integer> readingPreviewSize;
    private int pageWidth;
    private int pageHeight;
    private int rotation;
    private long pixelLimit;
    private List<Integer> coverSize;
    private String unlocked;
    private String locked;
    private String passwordWarning;
}
