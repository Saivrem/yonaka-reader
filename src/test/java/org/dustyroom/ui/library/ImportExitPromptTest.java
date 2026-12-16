package org.dustyroom.ui.library;

import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.ImportExitFixture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.nio.file.Path;

import static javax.swing.JOptionPane.INFORMATION_MESSAGE;
import static javax.swing.JOptionPane.WARNING_MESSAGE;

class ImportExitPromptTest extends ImportExitFixture {
    private ImportReport report;
    private ImportExitPrompt prompt;

    @ParameterizedTest(name = "{2} changes to {3} in {1}")
    @CsvFileSource(resources = "/ui/import-exit.csv")
    void successfulScanUpdatesTheSamePrompt(Path folder, String language, String question, String result,
                                            boolean skipped) {
        Edt.run(() -> {
            openPrompt(folder, skipped);
            checkQuestionIn(prompt, language, question);

            finishScan(false, null);

            checkResult(prompt, result, INFORMATION_MESSAGE);
        });
    }

    @ParameterizedTest(name = "{0} returns {1}")
    @CsvFileSource(resources = "/ui/import-exit-actions.csv")
    void userCanStopOrCancel(String button, int choice) {
        Edt.run(() -> {
            openRefreshPrompt();

            click(prompt, button);

            checkChoice(prompt, choice);
        });
    }

    @ParameterizedTest(name = "{2} leaves the exit decision to the user")
    @CsvFileSource(resources = "/ui/import-exit-interruptions.csv")
    void interruptedScanWaitsForAnExplicitChoice(boolean stopped, String error, String message) {
        Edt.run(() -> {
            openRefreshPrompt();

            finishScan(stopped, error);

            checkResult(prompt, message, WARNING_MESSAGE);
        });
    }

    private void openRefreshPrompt() {
        openPrompt(null, false);
    }

    private void openPrompt(Path folder, boolean skipped) {
        report = folder == null ? new ImportReport() : new ImportReport(folder);
        prompt = new ImportExitPrompt(report);
        if (skipped) {
            report.update(skippedFolder);
        }
    }

    private void finishScan(boolean stopped, String failure) {
        report.finish(stopped, failure);
        prompt.finished();
    }
}
