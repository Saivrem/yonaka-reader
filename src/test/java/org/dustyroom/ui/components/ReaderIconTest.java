package org.dustyroom.ui.components;

import org.dustyroom.ui.support.paint.PaintFixture;
import org.junit.jupiter.api.Test;

class ReaderIconTest {
    @Test
    void paintsGridMenuIconWithoutAnOwningComponent() {
        PaintFixture.checkGridIcon();
    }
}
