package org.dustyroom.support.language;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.i18n.TranslationFiles;
import org.dustyroom.be.models.i18n.Language;
import org.dustyroom.support.LanguageFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

public abstract class CatalogFixture extends LanguageFixture {
    @TempDir
    private Path profile;
    private Path translations;
    protected TranslationFiles files;
    private final Formatting sample = Formatting.examples();

    @BeforeEach
    void useProfile() {
        files = new TranslationFiles(profile);
        translations = profile.resolve("translations");
    }

    protected Path input(String name) throws IOException {
        return Files.write(profile.resolve(name), bytes("/translations/" + name));
    }

    protected void expectEmptyProfile() {
        assertEquals(List.of(), files.load());
        assertFalse(Files.exists(translations));
    }

    protected void install(String name) throws IOException {
        I18n.install(files.save(Messages.parse(name + ".json"), true));
    }

    protected void reload(String id) {
        I18n.loadProfile(files.load(), id);
    }

    protected void expectOverride(String name) {
        Language expected = expected(name);
        assertEquals(List.of(expected), files.load(), name);
        Messages.assertCatalog(expected, I18n.language());
        assertEquals(expected.getMessages().get("ui.open_a_book"), I18n.text("ui.open_a_book"));
        assertEquals(sample.getOpen(), I18n.english().getMessages().get("ui.open_a_book"));
        assertEquals(sample.getCancel(), I18n.text("ui.cancel"));
        List<Language> english = I18n.languages()
                                     .stream()
                                     .filter(language -> language.getId().equals(expected.getId()))
                                     .toList();
        assertEquals(List.of(expected), english, name);
    }

    protected Language importEnglish() throws IOException {
        Language imported = TranslationFiles.read(input("en-us.json"));
        expectCatalog("imported", imported);
        Language saved = files.save(imported, false);
        expectCatalog("imported", saved);
        return imported;
    }

    protected Language saveUnderNewName(Language source) throws IOException {
        String name = sample.getNewName();
        Language renamed = files.save(new Language(name, name, source.getMessages()), false);
        expectCatalog("renamed", renamed);
        return renamed;
    }

    protected void expectRenamedCatalog() {
        expectCatalog("renamed", I18n.language());
        assertEquals(sample.getImportedProgress(),
                I18n.text("reading.progress", sample.getImportedPage(), sample.getImportedPages()));
        assertEquals(List.of(expected("imported"), expected("renamed")), files.load());
    }

    protected void checkExport(Language renamed) throws IOException {
        Path exported = profile.resolve(renamed.getId() + ".json");
        TranslationFiles.write(exported, renamed, false);
        expectCatalog("renamed", TranslationFiles.read(exported));
        assertEquals(-1L, Files.mismatch(exported, translations.resolve(exported.getFileName())));
    }

    protected void expectOriginalOnDisk() throws IOException {
        expectCatalog("imported", TranslationFiles.read(translations.resolve("en-US.json")));
    }

    protected void saveBundledEnglish() throws IOException {
        files.save(I18n.english(), false);
    }

    protected Path addBrokenCatalog() throws IOException {
        return Files.copy(input("empty.json"), translations.resolve("broken.json"));
    }

    protected void expectOnlyBundledEnglish() {
        assertEquals(List.of(json("/i18n/en-US.json", Language.class)), files.load());
    }

    protected void expectInvalidFile(Path path) {
        assertThrows(IOException.class, () -> TranslationFiles.read(path));
    }

    protected void saveUnsafeName() throws IOException {
        files.save(json("/translations/unsafe.json", Language.class), false);
    }

    protected void expectNoEscapedFile() {
        assertFalse(Files.exists(profile.resolve("outside.json")));
    }

    private void expectCatalog(String name, Language actual) {
        Messages.assertCatalog(expected(name), actual);
    }

    private Language expected(String name) {
        return json("/translations/expected/" + name + ".json", Language.class);
    }
}
