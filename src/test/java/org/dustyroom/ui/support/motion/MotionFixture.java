package org.dustyroom.ui.support.motion;

import com.google.gson.reflect.TypeToken;
import org.dustyroom.be.io.ImageDecoder;
import org.dustyroom.be.io.JsonSerde;
import org.dustyroom.be.models.state.FitMode;
import org.dustyroom.ui.components.ImageComponent;
import org.dustyroom.ui.components.ReaderGestures;
import org.junit.jupiter.api.BeforeEach;

import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionListener;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.DoubleConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

public abstract class MotionFixture {
    private MotionData data;
    private ImageComponent image;
    private JScrollPane scroll;
    private MouseMotionListener[] mouseHandlers;
    private MotionStep expected;

    @BeforeEach
    final void openPage() throws Exception {
        data = gestures();
        BufferedImage page;
        try (InputStream input = resource("grid.png");
             MemoryCacheImageInputStream source = new MemoryCacheImageInputStream(input)) {
            page = Objects.requireNonNull(ImageDecoder.read(source));
        }

        SwingUtilities.invokeAndWait(() -> {
            image = new ImageComponent();
            // Fix the extent independently of platform scrollbar and border sizes.
            scroll = new JScrollPane(image, JScrollPane.VERTICAL_SCROLLBAR_NEVER, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
            scroll.setBorder(null);
            scroll.setViewportBorder(null);
            scroll.setSize(data.getViewport());
            ReaderGestures.install(image, scroll, _ -> fail("Unexpected page turn"), () -> {});
            mouseHandlers = image.getMouseMotionListeners();
            image.restoreView(FitMode.ORIGINAL, 1);
            image.setImageAndCenter(page, scroll);
            scroll.getViewport().setViewPosition(data.getStart());
        });
    }

    private static InputStream resource(String name) {
        return Objects.requireNonNull(MotionFixture.class.getResourceAsStream("/motion/" + name), name);
    }

    private static MotionData gestures() throws IOException {
        try (InputStreamReader reader = new InputStreamReader(resource("gestures.json"), StandardCharsets.UTF_8)) {
            return JsonSerde.read(reader, TypeToken.get(MotionData.class));
        }
    }

    protected static Set<String> wheelZooms() throws IOException {
        return gestures().getZoom().keySet();
    }

    protected void zoomWithWheel(String scenario) throws Exception {
        List<MotionStep> steps = data.getZoom().get(scenario);
        SwingUtilities.invokeAndWait(() -> steps.forEach(step -> wheel(step, InputEvent.CTRL_DOWN_MASK)));
    }

    protected <T extends MouseMotionListener> T mouseHandler(Class<T> type) {
        return Arrays.stream(mouseHandlers)
                     .filter(type::isInstance)
                     .map(type::cast)
                     .findFirst()
                     .orElseThrow();
    }

    protected void pinchAcrossPage(DoubleConsumer magnify) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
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
                }
                checkView(step);
            }
        });
    }

    protected void scrollAndShiftViewport() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            wheel(data.getWheelBeforeShift(), 0);
            scroll.setLocation(data.getViewportShift());
        });
    }

    protected void pinchWithoutMovingPointer(DoubleConsumer magnify) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MotionStep step = data.getPinchAfterShift();
            magnify.accept(step.getFactor());
            checkView(step);
        });
    }

    protected void scrollBetweenZooms() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            wheel(data.getBeforeScroll(), InputEvent.CTRL_DOWN_MASK);
            JScrollBar bar = scroll.getVerticalScrollBar();
            for (int i = 0; i < data.getScroll().getCount(); i++) {
                bar.setValue(bar.getValue() + bar.getUnitIncrement());
            }
            checkView(data.getScroll());
            wheel(data.getAfterScroll(), InputEvent.CTRL_DOWN_MASK);
        });
    }

    protected void zoomFromMargin() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            image.zoomAtCenter(data.getMarginScale(), scroll);
            wheel(data.getMargin(), InputEvent.META_DOWN_MASK);
        });
    }

    protected void zoomAtCenterAndBack() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (MotionStep step : data.getCenter()) {
                image.zoomAtCenter(step.getFactor(), scroll);
                checkView(step);
            }
        });
    }

    protected void panAndReverse() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (MotionStep step : data.getPan()) {
                wheel(step, step.isHorizontal() ? InputEvent.SHIFT_DOWN_MASK : 0);
            }
        });
    }

    private void wheel(MotionStep step, int modifiers) {
        Point point = Objects.requireNonNullElse(step.getPointer(), data.getPointer());
        double rotation = step.getRotation();
        for (int i = 0; i < step.getCount(); i++) {
            scroll.dispatchEvent(new MouseWheelEvent(scroll, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(),
                    modifiers, point.x, point.y, point.x, point.y, 0, false,
                    MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, (int) rotation, rotation));
        }
        checkView(step);
    }

    protected void dragAndRelease() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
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
        Point point = SwingUtilities.convertPoint(scroll.getViewport(), pointer, image);
        Point screen = new Point(pointer);
        SwingUtilities.convertPointToScreen(screen, scroll.getViewport());
        boolean down = id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_DRAGGED;
        boolean buttonEvent = id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_RELEASED;
        int modifiers = down ? InputEvent.BUTTON1_DOWN_MASK : 0;
        int button = buttonEvent ? MouseEvent.BUTTON1 : MouseEvent.NOBUTTON;
        image.dispatchEvent(new MouseEvent(image, id, System.currentTimeMillis(), modifiers,
                point.x, point.y, screen.x, screen.y, 0, false, button));
    }

    private void checkView(MotionStep step) {
        expected = step;
        assertEquals(step.getPosition(), scroll.getViewport().getViewPosition(), "viewport position");
        assertEquals(step.getScale(), image.getScale(), 1e-10, "page scale");
    }

    protected void assertStillOnNextTurn() throws Exception {
        SwingUtilities.invokeAndWait(() -> checkView(expected));
    }
}
