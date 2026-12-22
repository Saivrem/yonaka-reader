package org.dustyroom.support.storage;

import lombok.Getter;
import org.dustyroom.be.models.state.BookState;

@Getter
final class VolumeCoverData {
    private String series;
    private String firstVolume;
    private BookState position;
    private String originalCover;
    private String replacementCover;
    private String renamedPage;
    private String offline;
}
