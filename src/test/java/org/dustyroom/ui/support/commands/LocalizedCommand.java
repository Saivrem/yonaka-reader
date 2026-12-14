package org.dustyroom.ui.support.commands;

import lombok.Getter;

import java.util.Map;

@Getter
public final class LocalizedCommand {
    private String id;
    private String name;
    private String description;
    private String expectedKey;
    private Map<String, String> hints;
}
