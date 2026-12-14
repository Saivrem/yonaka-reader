package org.dustyroom.be.iterators;

import org.dustyroom.support.books.VolumeCase;
import org.dustyroom.support.books.VolumeFixture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;

class VolumePageIteratorTest extends VolumeFixture {
    @ParameterizedTest(name = "{0}")
    @MethodSource("volumes")
    void switchingVolumesConsumesTheReturnedPage(VolumeCase example) throws IOException {
        openFirstVolume(example);
        checkPage("first page", reader.next());

        checkPage("next volume", reader.nextVol());
        checkPage("next page after moving forward", reader.next());

        checkPage("previous volume", reader.prevVol());
        checkPage("next page after moving back", reader.next());
        checkComplete();
    }
}
