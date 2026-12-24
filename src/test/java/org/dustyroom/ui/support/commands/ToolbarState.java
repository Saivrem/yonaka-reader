package org.dustyroom.ui.support.commands;

import lombok.Getter;
import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.state.FitMode;
import org.dustyroom.be.models.view.ViewerFrame;

import java.util.List;

@Getter
final class ToolbarState {
    private int first;
    private int last;
    private int count;
    private boolean twoPage;
    private boolean preview;
    private ReadingMode reading;
    private FitMode fit;
    private boolean fullscreen;
    private String position;
    private List<String> disabled;
    private List<String> selected;

    ViewerFrame frame() {
        if (count == 0) {
            return null;
        }
        return new ViewerFrame(null, "Book", null, first, last, count, twoPage, reading, null).setPreview(preview);
    }
}
