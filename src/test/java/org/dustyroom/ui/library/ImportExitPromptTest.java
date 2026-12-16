package org.dustyroom.ui.library;

import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.ImportExitFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.nio.file.Path;

import static javax.swing.JOptionPane.INFORMATION_MESSAGE;
import static javax.swing.JOptionPane.WARNING_MESSAGE;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ImportExitPromptTest extends ImportExitFixture {
    @ParameterizedTest(name = "{2} changes to {3} in {1}")
    @CsvFileSource(resources = "/ui/import-exit.csv")
    void successfulScanUpdatesTheSamePrompt(Path folder, String language, String question, String result) {
        Edt.run(() -> {
            ImportReport report = new ImportReport(folder);
            ImportExitPrompt prompt = new ImportExitPrompt(report);
            selectLanguage(language);
            checkQuestion(prompt, question);

            report.finish(false, null);
            prompt.finished();

            checkResult(prompt, result, INFORMATION_MESSAGE);
        });
    }

    @ParameterizedTest(name = "{0} returns {1}")
    @CsvFileSource(resources = "/ui/import-exit-actions.csv")
    void userCanStopOrCancel(String button, int choice) {
        Edt.run(() -> {
            ImportExitPrompt prompt = new ImportExitPrompt(new ImportReport());

            click(prompt, button);

            assertEquals(choice, prompt.getValue());
        });
    }

    @Test
    void inaccessibleFoldersAreReportedInTheExitNotice() {
        Edt.run(() -> {
            ImportReport report = new ImportReport();
            ImportExitPrompt prompt = new ImportExitPrompt(report);
            report.update(skippedFolder);

            report.finish(false, null);
            prompt.finished();

            checkResult(prompt, "import.quitSkipped", INFORMATION_MESSAGE);
        });
    }

    @ParameterizedTest(name = "{2} leaves the exit decision to the user")
    @CsvFileSource(resources = "/ui/import-exit-interruptions.csv")
    void interruptedScanWaitsForAnExplicitChoice(boolean stopped, String error, String message) {
        Edt.run(() -> {
            ImportReport report = new ImportReport();
            ImportExitPrompt prompt = new ImportExitPrompt(report);

            report.finish(stopped, error);
            prompt.finished();

            checkResult(prompt, message, WARNING_MESSAGE);
        });
    }
}
