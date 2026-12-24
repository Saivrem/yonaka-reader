package org.dustyroom.ui.support.motion;

import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.state.FitMode;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.ViewerTheme;
import org.dustyroom.be.models.view.PageSpread;
import org.dustyroom.ui.components.ImageComponent;
import org.dustyroom.ui.components.ReaderGestures;
import org.dustyroom.ui.components.ViewportState;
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

    protected void showPage(String name, FitMode fit) {
        BufferedImage page = data.page(name);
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
        PageSpread spread = new SpreadRenderer().compose(data.page("first"), data.page("second"), true);
        Edt.run(() -> {
            image = new ImageComponent();
            scroll = new JScrollPane(image);
            image.setSpreadAndCenter(spread, scroll);
            for (MotionStep step : data.getResizes()) {
                scroll.getViewport().setSize(step.getSize());
                image.setFitMode(FitMode.FIT_SCREEN);
                assertEquals(step.getScale(), image.getScale(), 1e-6, step.getSize()::toString);
                assertEquals(step.getPreferred(), image.getPreferredSize(), step.getSize()::toString);
            }
        });
    }

    protected void refineZoomedSpread() {
        SpreadRenderer renderer = new SpreadRenderer();
        BufferedImage first = data.page("first");
        BufferedImage second = data.page("second");
        PageSpread preview = renderer.compose(data.page("miniature"), data.page("small"), true,
                PageShape.from(first), PageShape.from(second));
        PageSpread full = renderer.compose(first, second, true);
        Edt.run(() -> {
            image = new ImageComponent();
            scroll = new JScrollPane(image);
            scroll.setSize(data.getViewport());
            image.setFitMode(FitMode.ORIGINAL);
            image.setSpreadAndCenter(preview, scroll);
            image.zoomAt(data.getCenter().getFactor(), data.getPointer(), scroll);
            scroll.getViewport().setViewPosition(data.getStart());

            image.refineSpread(full);
            assertEquals(FitMode.ORIGINAL, image.getFitMode());
            assertEquals(data.getCenter().getScale(), image.getScale());
            assertEquals(data.getRefinedSize(), image.getPreferredSize());
            assertEquals(data.getStart(), scroll.getViewport().getViewPosition());
        });
    }

    protected void restoreAfterPreview() {
        SpreadRenderer renderer = new SpreadRenderer();
        PageSpread page = renderer.compose(data.page("original"), null, false);
        PageSpread preview = renderer.compose(data.page("miniature"), null, false);
        Edt.run(() -> {
            image.zoomAtCenter(data.getCenter().getFactor(), scroll);
            scroll.getViewport().setViewPosition(data.getStart());
            ViewportState saved = image.captureView(scroll);

            image.setFitMode(FitMode.FIT_SCREEN);
            image.setSpreadAndCenter(preview, scroll);
            image.restoreView(saved, page, scroll);

            assertEquals(FitMode.ORIGINAL, image.getFitMode());
            assertEquals(data.getCenter().getScale(), image.getScale());
            assertEquals(data.getStart(), scroll.getViewport().getViewPosition());
            image.restorePageFit();
            assertEquals(FitMode.ORIGINAL, image.getFitMode());
        });
    }

    protected void checkManualScaleSurvivesResize() {
        Edt.run(() -> {
            MotionStep step = data.getManualResize();
            image.restoreView(FitMode.ORIGINAL, step.getFactor());
            scroll.getViewport().setSize(step.getSize());
            image.updateScale();
            assertEquals(step.getScale(), image.getScale());
            assertEquals(step.getPreferred(), image.getPreferredSize());
        });
    }

    protected void swipeInBursts() {
        Edt.run(() -> {
            for (MotionStep step : data.getSwipes()) {
                PageEvents.wheel(scroll, data.getPointer(), step.getTime(), InputEvent.SHIFT_DOWN_MASK, step);
            }
            assertEquals(data.getTurns(), turns);
        });
    }

    protected void replaceScrolledPage() {
        BufferedImage replacement = data.page("replacement");
        Edt.run(() -> {
            scroll.getViewport().setViewPosition(data.getBeforeReplacement());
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
            for (MotionStep step : data.getPan()) {
                int modifiers = step.isHorizontal() ? InputEvent.SHIFT_DOWN_MASK : 0;
                PageEvents.wheel(scroll, data.getPointer(), step.getTime(), modifiers, step);
                assertEquals(step.getPosition(), scroll.getViewport().getViewPosition());
            }
            MotionStep zoom = data.getCenter();
            Dimension extent = scroll.getViewport().getExtentSize();
            Point expected = new Point(zoom.getPosition());
            expected.translate(extent.width / 2, extent.height / 2);
            image.zoomAtCenter(zoom.getFactor(), scroll);
            assertEquals(zoom.getScale(), image.getScale());
            assertEquals(expected, scroll.getViewport().getViewPosition());
            assertTrue(turns.isEmpty(), turns::toString);
        });
    }

    protected void swipeAtBottom() {
        Edt.run(() -> {
            scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum());
            Point bottom = scroll.getViewport().getViewPosition();
            MotionStep swipe = data.getBottomSwipe();
            PageEvents.wheel(scroll, data.getPointer(), swipe.getTime(), InputEvent.SHIFT_DOWN_MASK, swipe);
            assertEquals(bottom, scroll.getViewport().getViewPosition());
            assertTrue(turns.isEmpty(), turns::toString);
        });
    }

    protected void scrollAndDrag() {
        Edt.run(() -> {
            MotionStep start = data.getDrag().getFirst();
            MotionStep end = data.getDrag().getLast();
            Point initial = scroll.getViewport().getViewPosition();
            PageEvents.wheel(scroll, start.getPointer(), start.getTime(), 0, start);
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

    protected void checkManualZoomAcrossPages() {
        MotionStep zoom = data.getPageZoom();
        BufferedImage small = data.page("miniature");
        BufferedImage large = data.page("doubleSize");
        Edt.run(() -> {
            ImageComponent component = new ImageComponent();
            JScrollPane scroller = new JScrollPane(component);
            scroller.setSize(zoom.getSize());
            component.setFitMode(FitMode.FIT_WIDTH);
            component.setImageAndCenter(small, scroller);
            component.zoomAtCenter(zoom.getFactor(), scroller);
            assertEquals(FitMode.ORIGINAL, component.getFitMode());
            component.restorePageFit();
            component.setImageAndCenter(large, scroller);
            assertEquals(FitMode.FIT_WIDTH, component.getFitMode());
            component.setFitMode(FitMode.FIT_SCREEN);
            component.zoomAtCenter(1 / zoom.getFactor(), scroller);
            assertEquals(zoom.getScale(), component.getScale());
            assertDoesNotThrow(() -> new ReaderSettings(ViewerTheme.DARK, component.getFitMode(), component.getScale()));
        });
    }
}
