package org.dustyroom.ui.support.session;

import lombok.Getter;

import java.util.List;

@Getter
public final class DirectBook {
    private String name;
    private String selection;
    private String openingRoot;
    private List<String> imageFolders = List.of();
    private List<String> archives = List.of();
    private List<String> pdfs = List.of();
    private String initialPage = "first";
    private List<String> expectedVolumes;
}
