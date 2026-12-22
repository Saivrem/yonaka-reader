package org.dustyroom.ui.support.motion;

import org.dustyroom.be.io.ImageDecoder;
import org.dustyroom.be.models.state.FitMode;
import org.dustyroom.support.TestResources;
import org.dustyroom.ui.components.ImageComponent;
import org.dustyroom.ui.components.ReaderGestures;
import org.dustyroom.ui.support.Edt;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionListener;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.DoubleConsumer;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

public abstract class MotionFixture {
    private MotionData data;
    private ImageComponent image;
    private JScrollPane scroll;
    private MouseMotionListener[] mouseHandlers;
    private MotionStep expected;
    private final CountDownLatch saved = new CountDownLatch(1);
    private boolean zoomed;

    @BeforeEach
    final void openPage() throws IOException {
        data = gestures();
        BufferedImage page;
        try (InputStream input = new ByteArrayInputStream(TestResources.bytes("/motion/grid.png"));
             MemoryCacheImageInputStream source = new MemoryCacheImageInputStream(input)) {
            page = Objects.requireNonNull(ImageDecoder.read(source));
        }

        Edt.run(() -> {
            image = new ImageComponent();
            // Fix the extent independently of platform scrollbar and border sizes.
            scroll = new JScrollPane(image, JScrollPane.VERTICAL_SCROLLBAR_NEVER, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
            scroll.setBorder(null);
            scroll.setViewportBorder(null);
            scroll.setSize(data.getViewport());
            ReaderGestures.install(image, scroll, _ -> fail("Unexpected page turn"), saved::countDown);
            mouseHandlers = image.getMouseMotionListeners();
            image.restoreView(FitMode.ORIGINAL, 1);
            image.setImageAndCenter(page, scroll);
            scroll.getViewport().setViewPosition(data.getStart());
        });
    }

    @AfterEach
    final void awaitZoomSave() throws InterruptedException {
        if (zoomed) {
            assertTrue(saved.await(3, TimeUnit.SECONDS), "The deferred zoom save must finish");
        }
    }

    private static MotionData gestures() {
        return TestResources.json("/motion/gestures.json", MotionData.class);
    }

    protected static Set<String> wheelZooms() {
        return gestures().getZoom().keySet();
    }

    protected void scrollWithKeyboard(boolean horizontal, int direction, int presses) {
        int orientation = horizontal ? SwingConstants.HORIZONTAL : SwingConstants.VERTICAL;
        Edt.run(() -> {
            for (int press = 0; press < presses; press++) {
                ReaderGestures.scrollByUnit(scroll, orientation, direction);
            }
        });
    }

    protected void checkKeyboardPosition(int expectedX, int expectedY) {
        Edt.run(() -> {
            assertEquals(new Point(expectedX, expectedY), scroll.getViewport().getViewPosition());
            assertEquals(1.0, image.getScale());
            assertEquals(FitMode.ORIGINAL, image.getFitMode());
            assertEquals(1, saved.getCount(), "Scrolling must not save zoom settings");
        });
    }

    protected void zoomWithWheel(String scenario) {
        List<MotionStep> steps = data.getZoom().get(scenario);
        Edt.run(() -> steps.forEach(step -> wheel(step, InputEvent.CTRL_DOWN_MASK)));
    }

    protected <T extends MouseMotionListener> T mouseHandler(Class<T> type) {
        return Arrays.stream(mouseHandlers)
                     .filter(type::isInstance)
                     .map(type::cast)
                     .findFirst()
                     .orElseThrow();
    }

    protected void pinchAcrossPage(DoubleConsumer magnify) {
        Edt.run(() -> {
            int event = MouseEvent.MOUSE_ENTERED;
            for (MotionStep step : data.getPinch()) {
                if (step.getPointer() == null) {
                    mouse(MouseEvent.MOUSE_EXITED, data.getPointer());
                } else {
                    mouse(event, step.getPointer());
                    event = MouseEvent.MOUSE_MOVED;
                }
                for (int i = 0; i < step.getCount(); i++) {
                    magnify.accept(step.getFactor());
                    zoomed = true;
                }
                checkView(step);
            }
        });
    }

    protected void scrollAndShiftViewport() {
        Edt.run(() -> {
            wheel(data.getWheelBeforeShift(), 0);
            scroll.setLocation(data.getViewportShift());
        });
    }

    protected void pinchWithoutMovingPointer(DoubleConsumer magnify) {
        Edt.run(() -> {
            MotionStep step = data.getPinchAfterShift();
            magnify.accept(step.getFactor());
            zoomed = true;
            checkView(step);
        });
    }

    protected void scrollBetweenZooms() {
        Edt.run(() -> {
            wheel(data.getBeforeScroll(), InputEvent.CTRL_DOWN_MASK);
            JScrollBar bar = scroll.getVerticalScrollBar();
            for (int i = 0; i < data.getScroll().getCount(); i++) {
                bar.setValue(bar.getValue() + bar.getUnitIncrement());
            }
            checkView(data.getScroll());
            wheel(data.getAfterScroll(), InputEvent.CTRL_DOWN_MASK);
        });
    }

    protected void zoomFromMargin() {
        Edt.run(() -> {
            image.zoomAtCenter(data.getMarginScale(), scroll);
            wheel(data.getMargin(), InputEvent.META_DOWN_MASK);
        });
    }

    protected void zoomAtCenterAndBack() {
        Edt.run(() -> {
            for (MotionStep step : data.getCenter()) {
                image.zoomAtCenter(step.getFactor(), scroll);
                checkView(step);
            }
        });
    }

    protected void panAndReverse() {
        Edt.run(() -> {
            for (MotionStep step : data.getPan()) {
                wheel(step, step.isHorizontal() ? InputEvent.SHIFT_DOWN_MASK : 0);
            }
        });
    }

    private void wheel(MotionStep step, int modifiers) {
        Point point = Objects.requireNonNullElse(step.getPointer(), data.getPointer());
        for (int i = 0; i < step.getCount(); i++) {
            PageEvents.wheel(scroll, point, step.getTime() + i, modifiers, step);
            if (modifiers == InputEvent.CTRL_DOWN_MASK || modifiers == InputEvent.META_DOWN_MASK) {
                zoomed = true;
            }
        }
        checkView(step);
    }

    protected void dragAndRelease() {
        Edt.run(() -> {
            List<MotionStep> drag = data.getDrag();
            mouse(MouseEvent.MOUSE_PRESSED, data.getPointer());
            for (MotionStep step : drag) {
                mouse(MouseEvent.MOUSE_DRAGGED, step.getPointer());
                checkView(step);
            }
            mouse(MouseEvent.MOUSE_RELEASED, drag.getLast().getPointer());
            checkView(drag.getLast());
        });
    }

    private void mouse(int id, Point pointer) {
        PageEvents.mouse(image, scroll, id, pointer);
    }

    private void checkView(MotionStep step) {
        expected = step;
        assertEquals(step.getPosition(), scroll.getViewport().getViewPosition(), "viewport position");
        assertEquals(step.getScale(), image.getScale(), 1e-10, "page scale");
    }

    protected void assertStillOnNextTurn() {
        Edt.run(() -> checkView(expected));
    }
}
