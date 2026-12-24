package org.dustyroom.be.sources;

import org.dustyroom.be.models.book.Picture;
import org.dustyroom.support.books.RasterThumbnailFixture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;

class RasterThumbnailTest extends RasterThumbnailFixture {
    @ParameterizedTest(name = "{0}, archived={1}, request={2}×{3}")
    @CsvFileSource(resources = "/books/raster-thumbnails.csv")
    void samplesLargePagesAndRetainsSmallOnesAfterClose(String sample, boolean archived, int width, int height,
                                                       int expectedWidth, int expectedHeight) throws IOException {
        openRaster(sample, archived);

        Picture thumbnail = readThumbnail(width, height);

        expectBlueThumbnail(thumbnail, expectedWidth, expectedHeight);
        deleteSource();
    }

    @ParameterizedTest(name = "{0}, archived={1}")
    @CsvFileSource(resources = "/books/gif-thumbnails.csv")
    void preservesTheFirstCompositedGifFrame(String sample, boolean archived, int width, int height, int color)
            throws IOException {
        openRaster(sample, archived);

        Picture thumbnail = readThumbnail(1, 1);

        expectGifCanvas(thumbnail, width, height, color);
    }

    @ParameterizedTest(name = "{0}, archived={1}, full={2}")
    @CsvFileSource(resources = "/books/raster-cancellation.csv")
    void discardsCancelledReadsWithoutAffectingTheNextPage(String sample, boolean archived, boolean full)
            throws IOException {
        openRaster(sample, archived);

        cancelDuringRead(full);

        expectFullPage();
    }
}
