package org.dustyroom.ui.support;

import lombok.experimental.UtilityClass;

import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;

@UtilityClass
public class Edt {
    public static void run(Runnable task) {
        if (SwingUtilities.isEventDispatchThread()) {
            task.run();
            return;
        }

        try {
            SwingUtilities.invokeAndWait(task);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted waiting for Swing", interrupted);
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof Error error) {
                throw error;
            }
            if (cause instanceof RuntimeException exception) {
                throw exception;
            }
            throw new AssertionError("Swing action failed", cause);
        }
    }

    public static <T> T call(Supplier<T> task) {
        AtomicReference<T> result = new AtomicReference<>();
        run(() -> result.set(task.get()));
        return result.get();
    }
}
