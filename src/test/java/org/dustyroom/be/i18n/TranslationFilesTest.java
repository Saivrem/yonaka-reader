package org.dustyroom.be.i18n;

import org.dustyroom.be.models.i18n.Language;
import org.dustyroom.support.language.CatalogFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.dustyroom.support.language.Messages.parse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TranslationFilesTest extends CatalogFixture {
    @Test
    void localSaveOverridesBundledEnglishImmediatelyAndAfterRestart() throws IOException {
        assertTrue(files.load().isEmpty());
        assertFalse(Files.exists(translations));

        install("override.json");
        assertSingleOverride("Read something");
        reload("en");
        assertSingleOverride("Read something");

        install("updated.json");
        assertEquals(List.of(parse("updated.json")), files.load());
    }

    @Test
    void importsExportsAndReopensRenamedCatalogs() throws IOException {
        Language imported = TranslationFiles.read(input("en-us.json"));
        assertEquals(parse("en-us.json"), imported);
        files.save(imported, false);
        assertThrows(FileAlreadyExistsException.class, () -> files.save(imported, false));

        String name = "Вася-перевод";
        Language renamed = files.save(new Language(name, name, imported.getMessages()), false);
        reload(name);
        assertEquals(renamed, I18n.language());
        assertEquals("2\n9", I18n.text("reading.progress", 2, 9));
        checkExport(renamed);
        assertEquals(imported, TranslationFiles.read(translations.resolve("en-US.json")));
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/translations/malformed.csv")
    void rejectsMalformedCatalogFields(String example) throws IOException {
        Path file = input(example);
        assertThrows(IOException.class, () -> TranslationFiles.read(file));
    }

    @Test
    void malformedFilesDoNotReplaceValidCatalogs() throws IOException {
        Language valid = files.save(I18n.english(), false);
        Path invalid = Files.copy(input("empty.json"), translations.resolve("broken.json"));
        assertThrows(IOException.class, () -> TranslationFiles.read(invalid));
        assertEquals(List.of(valid), files.load());
    }

    @Test
    void unsafeNamesCannotEscapeTheTranslationsDirectory() throws IOException {
        Language unsafe = new Language("../outside", "Unsafe", Map.of());
        assertThrows(IOException.class, () -> files.save(unsafe, false));
        assertFalse(Files.exists(profile.resolve("outside.json")));
    }
}
