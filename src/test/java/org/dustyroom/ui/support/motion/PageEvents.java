package org.dustyroom.ui.support.motion;

import lombok.experimental.UtilityClass;
import org.dustyroom.ui.components.ImageComponent;

import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

@UtilityClass
class PageEvents {
    static void wheel(JScrollPane scroll, Point point, long time, int modifiers, double rotation) {
        scroll.dispatchEvent(new MouseWheelEvent(scroll, MouseEvent.MOUSE_WHEEL, time,
                modifiers, point.x, point.y, point.x, point.y, 0, false,
                MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, (int) rotation, rotation));
    }

    static void mouse(ImageComponent image, JScrollPane scroll, int id, Point pointer) {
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
}
