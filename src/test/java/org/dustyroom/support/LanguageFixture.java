package org.dustyroom.support;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.i18n.Language;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.parallel.Isolated;

import java.util.List;

@Isolated
public abstract class LanguageFixture {
    private List<Language> catalogs;
    private String selected;

    @BeforeEach
    protected void selectEnglish() {
        catalogs = I18n.languages();
        selected = I18n.language().getId();
        I18n.loadProfile(List.of(), "en-US");
    }

    @AfterEach
    protected void restoreLanguage() {
        I18n.loadProfile(catalogs, selected);
    }
}
