package org.dustyroom.ui.support;

import lombok.experimental.UtilityClass;

import java.awt.Component;
import java.awt.Container;
import java.util.Arrays;
import java.util.stream.Stream;

@UtilityClass
public class Components {
    public static <T extends Component> Stream<T> find(Container root, Class<T> type) {
        return children(root)
                .filter(type::isInstance)
                .map(type::cast);
    }

    private static Stream<Component> children(Container root) {
        return Arrays
                .stream(root.getComponents())
                .flatMap(child -> child instanceof Container container
                        ? Stream.concat(Stream.of(child), children(container)) : Stream.of(child));
    }

    public static void layout(Container parent) {
        parent.doLayout();
        for (Component child : parent.getComponents()) {
            if (child instanceof Container container) {
                layout(container);
            }
        }
        parent.doLayout();
    }
}
