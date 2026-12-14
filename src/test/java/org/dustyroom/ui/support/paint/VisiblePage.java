package org.dustyroom.ui.support.paint;

import lombok.Getter;
import org.dustyroom.ui.components.ImageComponent;

final class VisiblePage extends ImageComponent {
    @Getter
    private int repaints;

    @Override
    public boolean isShowing() {
        return true;
    }

    @Override
    public void repaint() {
        repaints++;
    }

    void resetRepaints() {
        repaints = 0;
    }
}
