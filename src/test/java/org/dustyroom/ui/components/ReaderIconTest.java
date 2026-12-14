package org.dustyroom.ui.components;

import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.paint.PaintFixture;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ReaderIconTest {
    @Test
    void paintsGridMenuIconWithoutAnOwningComponent() {
        BufferedImage image = Edt.call(() -> PaintFixture.render(new ReaderIcon(ReaderIconKind.PAGE_GRID, 24), 1));
        assertTrue(image.getColorModel().getAlpha(image.getRGB(12, 12)) > 0);
    }
}
