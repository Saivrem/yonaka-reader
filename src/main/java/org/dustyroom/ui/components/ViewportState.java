package org.dustyroom.ui.components;

import lombok.Value;
import org.dustyroom.be.models.animation.AnimatedPage;
import org.dustyroom.be.models.state.FitMode;

import java.util.List;

/** The last completed view, retained only while the next page is a preview. */
@Value
public class ViewportState {
    FitMode fitMode;
    FitMode pageFit;
    double scale;
    int x;
    int y;
    List<AnimatedPage> animations;
}
