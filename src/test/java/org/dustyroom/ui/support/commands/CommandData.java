package org.dustyroom.ui.support.commands;

import lombok.Getter;

import java.util.List;
import java.util.Map;

@Getter
final class CommandData {
    private Map<String, String> shortcuts;
    private Map<String, String> labels;
    private Map<String, String> library;
    private LocalizedCommand libraryCommand;
    private Map<String, String> conflict;
    private Map<String, String> typing;
    private Map<String, String> custom;
    private Map<String, Map<String, String>> bindings;
    private List<String> topLevel;
    private Map<String, List<MenuEntry>> menus;
    private List<MenuEntry> fullscreenItems;
    private String fullscreenKey;
    private String openTitle;
    private String openKey;
    private List<String> openInvocations;
    private List<String> libraryInvocations;
}
