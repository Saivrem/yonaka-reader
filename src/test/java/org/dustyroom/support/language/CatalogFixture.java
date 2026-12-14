package org.dustyroom.support.language;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.i18n.TranslationFiles;
import org.dustyroom.be.models.i18n.Language;
import org.dustyroom.support.LanguageFixture;
import org.dustyroom.support.TestResources;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public abstract class CatalogFixture extends LanguageFixture {
    @TempDir
    protected Path profile;
    protected TranslationFiles files;
    protected Path translations;

    @BeforeEach
    void useProfile() {
        files = new TranslationFiles(profile);
        translations = profile.resolve("translations");
    }

    protected Path input(String name) throws IOException {
        return Files.write(profile.resolve(name), TestResources.bytes("/translations/" + name));
    }

    protected void install(String example) throws IOException {
        I18n.install(files.save(Messages.parse(example), true));
    }

    protected void reload(String id) throws IOException {
        I18n.loadProfile(files.load(), id);
    }

    protected void assertSingleOverride(String expected) {
        assertEquals(expected, I18n.text("ui.open_a_book"));
        assertEquals("Open a book", I18n.english().getMessages().get("ui.open_a_book"));
        assertEquals(I18n.english().getMessages().get("ui.cancel"), I18n.text("ui.cancel"));
        List<Language> english = I18n.languages()
                .stream()
                .filter(language -> language.getId().equals("en-US"))
                .toList();
        assertEquals(List.of(I18n.language()), english);
    }

    protected void checkExport(Language renamed) throws IOException {
        Path exported = profile.resolve(renamed.getId() + ".json");
        TranslationFiles.write(exported, renamed, false);
        assertEquals(renamed, TranslationFiles.read(exported));
        assertEquals(-1L, Files.mismatch(exported, translations.resolve(exported.getFileName())));
    }
}
