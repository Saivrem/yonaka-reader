package org.dustyroom.be.i18n;

import org.dustyroom.be.models.i18n.Language;
import org.dustyroom.support.language.CatalogFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class TranslationFilesTest extends CatalogFixture {
    @Test
    void localSaveOverridesBundledEnglishImmediatelyAndAfterRestart() throws IOException {
        expectEmptyProfile();

        install("override");
        expectOverride("override");
        reload("en");
        expectOverride("override");

        install("updated");
        expectOverride("updated");
    }

    @Test
    void importsExportsAndReopensRenamedCatalogs() throws IOException {
        Language imported = importEnglish();
        expectOriginalOnDisk();

        Language renamed = saveUnderNewName(imported);
        reload(renamed.getId());
        expectRenamedCatalog();
        checkExport(renamed);
        expectOriginalOnDisk();
    }

    @Test
    void duplicateImportLeavesOriginalIntact() throws IOException {
        Language imported = importEnglish();

        assertThrows(FileAlreadyExistsException.class, () -> files.save(imported, false));
        expectOriginalOnDisk();
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/translations/malformed.csv")
    void rejectsMalformedCatalogFields(String example) throws IOException {
        expectInvalidFile(input(example));
    }

    @Test
    void malformedFilesDoNotReplaceValidCatalogs() throws IOException {
        saveBundledEnglish();
        expectInvalidFile(addBrokenCatalog());

        expectOnlyBundledEnglish();
    }

    @Test
    void unsafeNamesCannotEscapeTheTranslationsDirectory() {
        assertThrows(IOException.class, this::saveUnsafeName);
        expectNoEscapedFile();
    }
}
