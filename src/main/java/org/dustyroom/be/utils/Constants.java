package org.dustyroom.be.utils;

import lombok.experimental.UtilityClass;

import java.util.List;
import java.util.stream.Stream;

@UtilityClass
public class Constants {
    public static final String PDF_EXTENSION = "pdf";
    public static final String ZIP_EXTENSION = "zip";
    public static final String CBZ_EXTENSION = "cbz";
    public static final List<String> IMAGE_FORMATS = List.of("jpg", "jpeg", "png", "gif");
    public static final List<String> ARCHIVE_FORMATS = List.of(ZIP_EXTENSION, CBZ_EXTENSION);
    public static final String[] SUPPORTED_FORMATS = Stream.concat(
            IMAGE_FORMATS.stream(),
            Stream.concat(ARCHIVE_FORMATS.stream(), Stream.of(PDF_EXTENSION))
    ).toArray(String[]::new);
    public static final List<String> FILTERED_PATH_PARTS = List.of("__MACOSX", ".DS_Store");

}
