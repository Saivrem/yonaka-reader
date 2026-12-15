package org.dustyroom.ui.components;

import org.dustyroom.support.LanguageFixture;
import org.dustyroom.ui.support.files.DropCase;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Arrays;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.json;

class FileDropHandlerTest extends LanguageFixture {
    static Stream<Named<DropCase>> drops() {
        return Arrays.stream(json("/ui/drop.json", DropCase[].class))
                .map(example -> Named.of(example.getName(), example));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("drops")
    void handsOffOnlySinglePathsWithoutFilesystemAccess(DropCase example) {
        example.dropAndCheck();
    }
}
