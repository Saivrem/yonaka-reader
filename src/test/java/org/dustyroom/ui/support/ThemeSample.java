package org.dustyroom.ui.support;

import lombok.Getter;
import org.dustyroom.be.models.state.ViewerTheme;

@Getter
public final class ThemeSample {
    private ViewerTheme mode;
    private String name;
    private String background;
}
