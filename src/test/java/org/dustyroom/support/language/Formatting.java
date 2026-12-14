package org.dustyroom.support.language;

import lombok.Getter;

import static org.dustyroom.support.TestResources.json;

@Getter
public final class Formatting {
    private int page;
    private int pages;
    private String chapter;
    private String reordered;
    private String open;
    private String resume;
    private String cancel;
    private String newName;
    private int importedPage;
    private int importedPages;
    private String importedProgress;

    public static Formatting examples() {
        return json("/translations/formatting.json", Formatting.class);
    }
}
