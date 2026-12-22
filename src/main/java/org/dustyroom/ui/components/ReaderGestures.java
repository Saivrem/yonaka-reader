package org.dustyroom.ui.components;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.utils.OSUtils;

import javax.swing.JComponent;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.logging.Logger;

/**
 * Keyboard and wheel scrolling, pointer-anchored zoom and grab-to-pan, without image I/O.
 */
@UtilityClass
public class ReaderGestures {
    static final int SCROLL_UNIT = 16;

    public static void install(ImageComponent image, JScrollPane scroll, Consumer<Boolean> swipe, Runnable changed) {
        // Let Swing combine repaints instead of synchronously blitting each intermediate position.
        scroll.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
        scroll.setWheelScrollingEnabled(false);
        scroll.getVerticalScrollBar().setUnitIncrement(SCROLL_UNIT);
        scroll.getHorizontalScrollBar().setUnitIncrement(SCROLL_UNIT);
        Timer save = new Timer(200, _ -> changed.run());
        save.setRepeats(false);
        ReaderMouseGestures mouse = new ReaderMouseGestures(image, scroll, save, swipe);
        scroll.addMouseWheelListener(mouse);
        image.addMouseListener(mouse);
        image.addMouseMotionListener(mouse);
        installMacMagnification(image, mouse::magnify);
    }

    public static void scrollByUnit(JScrollPane scroll, int orientation, int direction) {
        JScrollBar bar = orientation == SwingConstants.VERTICAL
                ? scroll.getVerticalScrollBar() : scroll.getHorizontalScrollBar();
        bar.setValue(bar.getValue() + direction * bar.getUnitIncrement(direction));
    }

    private static void installMacMagnification(JComponent component, DoubleConsumer zoom) {
        if (!OSUtils.isMac(OSUtils.currentName())) {
            return;
        }
        try {
            Class<?> listener = Class.forName("com.apple.eawt.event.MagnificationListener");
            Class<?> eventClass = Class.forName("com.apple.eawt.event.MagnificationEvent");
            Method magnification = eventClass.getMethod("getMagnification");
            Object proxy = Proxy.newProxyInstance(listener.getClassLoader(), new Class<?>[]{listener}, (self, method, args) -> {
                if (method.getName().equals("magnify")) {
                    double factor = Math.max(0.01, 1 + ((Number) magnification.invoke(args[0])).doubleValue());
                    if (SwingUtilities.isEventDispatchThread()) {
                        zoom.accept(factor);
                    } else {
                        SwingUtilities.invokeLater(() -> zoom.accept(factor));
                    }
                    return null;
                }
                return switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(self);
                    case "equals" -> self == args[0];
                    case "toString" -> "Yonaka magnification listener";
                    default -> null;
                };
            });
            Class.forName("com.apple.eawt.event.GestureUtilities")
                    .getMethod("addGestureListenerTo", JComponent.class, Class.forName("com.apple.eawt.event.GestureListener"))
                    .invoke(null, component, proxy);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            Logger.getLogger(ReaderGestures.class.getName())
                    .fine("Native pinch unavailable; Ctrl/Command-wheel zoom remains available: " + exception);
        }
    }
}
