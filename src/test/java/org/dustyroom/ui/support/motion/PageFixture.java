package org.dustyroom.ui.support.motion;

import org.dustyroom.be.models.state.FitMode;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.ViewerTheme;
import org.dustyroom.ui.components.ImageComponent;
import org.dustyroom.ui.components.ReaderGestures;
import org.dustyroom.ui.rendering.SpreadRenderer;
import org.dustyroom.ui.support.Edt;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JScrollPane;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class PageFixture {
    private final PageData data = json("/motion/pages.json", PageData.class);
    private final List<Boolean> turns = new ArrayList<>();
    private JScrollPane scroll;
    private ImageComponent image;
    private Point centered;

    private BufferedImage page(String name) {
        Dimension size = data.getPages().get(name);
        return new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_RGB);
    }

    protected void showPage(String name, FitMode fit) {
        BufferedImage page = page(name);
        Edt.run(() -> {
            image = new ImageComponent();
            scroll = new JScrollPane(image);
            scroll.setSize(data.getViewport());
            image.setFitMode(fit);
            image.setImageAndCenter(page, scroll);
            ReaderGestures.install(image, scroll, turns::add, () -> {});
        });
    }

    protected void resizeMixedSpread() {
        BufferedImage spread = new SpreadRenderer().compose(page("first"), page("second"), true);
        Edt.run(() -> {
            image = new ImageComponent();
            scroll = new JScrollPane(image);
            image.setImageAndCenter(spread, scroll);
            for (MotionStep step : data.getResizes()) {
                scroll.getViewport().setSize(step.getSize());
                image.setFitMode(FitMode.FIT_SCREEN);
                assertEquals(step.getScale(), image.getScale(), 1e-6, step.getSize()::toString);
                assertEquals(step.getPreferred(), image.getPreferredSize(), step.getSize()::toString);
            }
        });
    }

    protected void checkManualScaleSurvivesResize() {
        Edt.run(() -> {
            image.restoreView(FitMode.ORIGINAL, 1.5);
            scroll.getViewport().setSize(500, 300);
            image.updateScale();
            assertEquals(1.5, image.getScale());
        });
    }

    protected void swipeInBursts() {
        Edt.run(() -> {
            for (MotionStep step : data.getSwipes()) {
                PageEvents.wheel(scroll, data.getPointer(), step.getTime(), InputEvent.SHIFT_DOWN_MASK, step.getRotation());
            }
            assertEquals(data.getTurns(), turns);
        });
    }

    protected void replaceScrolledPage() {
        BufferedImage replacement = page("replacement");
        Edt.run(() -> {
            scroll.getViewport().setViewPosition(new Point(11, 90));
            image.setImageAndCenter(replacement, scroll);
            centered = new Point((replacement.getWidth() - scroll.getViewport().getWidth()) / 2, 0);
            assertEquals(centered, scroll.getViewport().getViewPosition());
        });
    }

    protected void checkCenterOnNextTurn() {
        Edt.run(() -> assertEquals(centered, scroll.getViewport().getViewPosition()));
    }

    protected void zoomToBothLimits() {
        Edt.run(() -> {
            scroll.getViewport().setViewPosition(data.getStart());
            for (MotionStep step : data.getZoom()) {
                image.zoomAt(step.getFactor(), data.getPointer(), scroll);
                assertEquals(step.getScale(), image.getScale());
                if (step.getPosition() != null) {
                    assertEquals(step.getPosition(), scroll.getViewport().getViewPosition());
                }
            }
        });
    }

    protected void panAndZoomAtCenter() {
        Edt.run(() -> {
            scroll.getViewport().setViewPosition(data.getPointer());
            PageEvents.wheel(scroll, data.getPointer(), 1000, 0, 1);
            PageEvents.wheel(scroll, data.getPointer(), 1000, 0, 1);
            PageEvents.wheel(scroll, data.getPointer(), 1000, InputEvent.SHIFT_DOWN_MASK, 1);
            assertEquals(data.getPan(), scroll.getViewport().getViewPosition());
            Dimension extent = scroll.getViewport().getExtentSize();
            Point expected = new Point(296 + extent.width / 2, 392 + extent.height / 2);
            image.zoomAtCenter(2, scroll);
            assertEquals(expected, scroll.getViewport().getViewPosition());
            assertTrue(turns.isEmpty(), turns::toString);
        });
    }

    protected void swipeAtBottom() {
        Edt.run(() -> {
            scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum());
            Point bottom = scroll.getViewport().getViewPosition();
            PageEvents.wheel(scroll, data.getPointer(), 1000, InputEvent.SHIFT_DOWN_MASK, 2);
            assertEquals(bottom, scroll.getViewport().getViewPosition());
            assertTrue(turns.isEmpty(), turns::toString);
        });
    }

    protected void scrollAndDrag() {
        Edt.run(() -> {
            MotionStep start = data.getDrag().getFirst();
            MotionStep end = data.getDrag().getLast();
            Point initial = scroll.getViewport().getViewPosition();
            PageEvents.wheel(scroll, start.getPointer(), 0, 0, start.getRotation());
            assertOffset(initial, start);
            PageEvents.mouse(image, scroll, MouseEvent.MOUSE_PRESSED, start.getPointer());
            PageEvents.mouse(image, scroll, MouseEvent.MOUSE_DRAGGED, end.getPointer());
            assertOffset(initial, end);
            PageEvents.mouse(image, scroll, MouseEvent.MOUSE_RELEASED, end.getPointer());
            assertTrue(turns.isEmpty(), turns::toString);
        });
    }

    private void assertOffset(Point origin, MotionStep step) {
        Point expected = new Point(origin);
        expected.translate(step.getPosition().x, step.getPosition().y);
        assertEquals(expected, scroll.getViewport().getViewPosition());
    }

    public static void checkManualZoomAcrossPages() {
        Edt.run(() -> {
            ImageComponent component = new ImageComponent();
            JScrollPane scroller = new JScrollPane(component);
            scroller.getViewport().setSize(800, 600);
            component.setFitMode(FitMode.FIT_WIDTH);
            component.setImageAndCenter(new BufferedImage(4, 8, BufferedImage.TYPE_INT_RGB), scroller);
            component.zoomAtCenter(1.1, scroller);
            assertEquals(FitMode.ORIGINAL, component.getFitMode());
            component.restorePageFit();
            component.setImageAndCenter(new BufferedImage(8, 16, BufferedImage.TYPE_INT_RGB), scroller);
            assertEquals(FitMode.FIT_WIDTH, component.getFitMode());
            component.setFitMode(FitMode.FIT_SCREEN);
            component.zoomAtCenter(1 / 1.1, scroller);
            assertTrue(component.getScale() <= 20);
            assertDoesNotThrow(() -> new ReaderSettings(ViewerTheme.DARK, component.getFitMode(), component.getScale()));
        });
    }
}
