package org.dustyroom.ui.support.commands;

import lombok.Getter;
import org.dustyroom.ui.components.ReaderIconKind;

import java.util.Map;

@Getter
final class ToolbarData {
    private int availableWidth;
    private String welcome;
    private String opening;
    private Map<String, ReaderIconKind> icons;
    private Map<String, ToolbarState> states;
}
