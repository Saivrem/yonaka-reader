package org.dustyroom.ui;

import com.formdev.flatlaf.ui.FlatNativeMacLibrary;
import org.dustyroom.ui.listeners.ComponentResizeListener;
import org.dustyroom.ui.i18n.UiText;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.animation.AnimatedPage;
import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.FitMode;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.ThemeMode;
import org.dustyroom.be.models.state.ViewerTheme;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.be.settings.ProfileManager;
import org.dustyroom.be.utils.FileUtils;
import org.dustyroom.be.utils.StorageUtils;
import org.dustyroom.ui.actions.ViewerActionState;
import org.dustyroom.ui.actions.ViewerActions;
import org.dustyroom.ui.components.*;
import org.dustyroom.ui.components.MenuBar;
import org.dustyroom.ui.library.LibraryController;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.loading.BackgroundTask;
import org.dustyroom.ui.loading.ViewerView;
import org.dustyroom.ui.settings.SettingsDialog;
import org.dustyroom.ui.settings.SettingsHost;
import org.dustyroom.ui.settings.SystemThemeMonitor;
import org.dustyroom.ui.utils.DialogUtils;
import org.dustyroom.ui.utils.UiUtils;
import org.dustyroom.ui.utils.PlatformUi;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.text.JTextComponent;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.text.ParseException;
import org.dustyroom.be.models.state.BookState;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import static org.dustyroom.be.utils.FileUtils.normalizedPath;
import static javax.swing.JFileChooser.FILES_AND_DIRECTORIES;
import static org.dustyroom.be.utils.Constants.SUPPORTED_FORMATS;
import static org.dustyroom.ui.utils.DialogUtils.showAbout;

public class ViewerController implements SettingsHost, ViewerView {
    private final Path database;
    private final SystemThemeMonitor themeMonitor;
    private final JFrame frame;
    private final GraphicsDevice graphicsDevice;
    private final ImageComponent imageComponent;
    private final JScrollPane scrollPane;
    private final AsyncViewerSession session;
    private ReaderSettings preferences;
    private KeyBindings keyBindings;
    private JComponent menuBar;
    private NavigationPanel navigationPanel;
    private ReaderSurface readerSurface;
    private ViewerActions actions;
    private ViewerFrame displayedFrame;
    private ViewerFrame completedFrame;
    private List<PageRef> completedPages = List.of();
    private ViewportState beforePreview;
    private FitMode initialFit;
    private ThumbnailPanel thumbnailPanel;
    private LibraryController libraryController;
    private List<Bookmark> bookmarks = List.of();
    private BookmarkPanel bookmarkPanel;
    private boolean thumbnailsVisible;
    private boolean groupRecentByFolder;
    private String lastDirectory;
    private boolean choosingFile;
    private final boolean nativeFullscreen = PlatformUi.usesScreenMenuBar() && FlatNativeMacLibrary.isLoaded();
    private boolean fullscreen;
    private boolean exiting;
    private boolean resetting;
    private boolean profileSwitchPending;
    private boolean applyingSettings;

    public ViewerController(JFrame frame, GraphicsDevice graphicsDevice, ImageComponent imageComponent, JScrollPane scrollPane, ReaderStore store, ReaderSettings settings) {
        this.frame = frame;
        this.preferences = settings.toBuilder().build();
        this.database = store.databasePath();
        this.lastDirectory = settings.getLastDirectory();
        this.thumbnailsVisible = settings.isThumbnailsVisible();
        this.groupRecentByFolder = settings.isGroupRecentByFolder();
        this.graphicsDevice = graphicsDevice;
        if (nativeFullscreen) {
            frame.addComponentListener(new ComponentResizeListener(() ->
                    updateFullscreen(FlatNativeMacLibrary.isWindowFullScreen(frame))));
        }
        this.imageComponent = imageComponent;
        this.scrollPane = scrollPane;
        this.session = new AsyncViewerSession(this, store);
        session.configureDefaults(preferences);
        themeMonitor = new SystemThemeMonitor(preferences.getThemeMode(), theme -> {
            if (theme != UiUtils.currentTheme()) {
                applyTheme(theme);
                saveSettings();
            }
        });
    }

    public void attachPanels(JComponent menuBar, NavigationPanel navigationPanel,
                             ReaderSurface readerSurface, ViewerActions actions) {
        this.menuBar = menuBar;
        this.navigationPanel = navigationPanel;
        this.readerSurface = readerSurface;
        this.actions = actions;
        keyBindings = new KeyBindings(actions);
        libraryController = new LibraryController(session, this::openTarget);
        readerSurface.setLibrary(libraryController.panel());
        ReaderGestures.install(imageComponent, scrollPane, this::swipePage, () -> {
            saveSettings();
            refreshControls();
        });
        readerSurface.setRecentHandlers(this::openRecent, session::removeRecentBooks);
        if (menuBar instanceof MenuBar menu) {
            menu.setRecentHandlers(this::openRecent, session::refreshRecentBooks);
            session.refreshBookmarks();
        }
        readerSurface.setRecentGrouping(groupRecentByFolder, grouped -> {
            groupRecentByFolder = grouped;
            session.setGroupRecentByFolder(grouped);
            saveSettings();
        });
        session.setGroupRecentByFolder(groupRecentByFolder);
        navigationPanel.updateState(displayedFrame);
        refreshControls();
    }

    public ThumbnailPanel createThumbnailPanel() {
        thumbnailPanel = new ThumbnailPanel(session::thumbnail,
                (number, page) -> {
                    session.goToThumbnail(number, page);
                    // Leave the list's local navigation bindings after mouse or Enter activation.
                    frame.requestFocusInWindow();
                }, this::toggleThumbnails);
        thumbnailPanel.setExpanded(thumbnailsVisible);
        thumbnailPanel.setVisible(false);
        actions.toggleThumbnails().putValue(Action.SELECTED_KEY, thumbnailsVisible);
        return thumbnailPanel;
    }

    public void openPageGrid() {
        if (thumbnailPanel == null || !thumbnailPanel.isVisible() || thumbnailPanel.isOpening()) {
            return;
        }
        if (!thumbnailsVisible) {
            toggleThumbnails();
        }
        thumbnailPanel.setGridMode(true);
    }

    public void toggleThumbnails() {
        thumbnailsVisible = !thumbnailsVisible;
        actions.toggleThumbnails().putValue(Action.SELECTED_KEY, thumbnailsVisible);
        thumbnailPanel.setExpanded(thumbnailsVisible);
        thumbnailPanel.setVisible(displayedFrame != null);
        frame.revalidate();
        SwingUtilities.invokeLater(() -> {
            imageComponent.updateScale();
            imageComponent.repaint();
        });
        saveSettings();
    }

    public void showHome() {
        if (resetting || profileSwitchPending) {
            return;
        }
        leaveReader();
        readerSurface.showWelcome();
        session.refreshRecentBooks();
    }

    public void showLibrary() {
        if (resetting || profileSwitchPending) {
            return;
        }
        leaveReader();
        libraryController.reload();
        readerSurface.showLibrary();
        libraryController.panel().showCollection();
    }

    private void leaveReader() {
        session.unload();
        displayedFrame = null;
        completedFrame = null;
        initialFit = null;
        if (fullscreen) {
            exitFullscreen();
        }
        completedPages = List.of();
        thumbnailPanel.showPages(completedPages);
        thumbnailPanel.setVisible(false);
        if (beforePreview == null) {
            imageComponent.setSpreadAndCenter(null, scrollPane);
        } else {
            imageComponent.restoreView(beforePreview, null, scrollPane);
            beforePreview = null;
        }
        navigationPanel.updateState(null);
        refreshControls();
        frame.setCursor(Cursor.getDefaultCursor());
        frame.setTitle(I18n.text("brand.name"));
    }

    public void openExternalFile(File file) {
        frame.setExtendedState(frame.getExtendedState() & ~Frame.ICONIFIED);
        frame.toFront();
        frame.requestFocus();
        openFile(file);
    }

    public void openFile(File file) {
        imageComponent.setAnimationPaused(true);
        session.open(file);
    }

    private void openRecent(BookSelection selection) {
        imageComponent.setAnimationPaused(true);
        session.openRecent(selection);
    }

    private void openTarget(ReadingTarget target) {
        imageComponent.setAnimationPaused(true);
        session.open(target);
    }

    public void chooseFile() {
        if (choosingFile || resetting) {
            return;
        }
        choosingFile = true;
        imageComponent.setAnimationPaused(true);
        actions.openFile().setEnabled(false);
        String requestedDirectory = lastDirectory;
        new BackgroundTask<>(_ -> FileUtils.resolve(requestedDirectory, System.getProperty("user.home")), task -> {
            try {
                File root = task.get();
                if (!resetting) {
                    showFileChooser(root);
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                imageComponent.setAnimationPaused(false);
            } catch (ExecutionException exception) {
                imageComponent.setAnimationPaused(false);
                DialogUtils.showError(frame, I18n.text("ui.unable_to_access_the_last_open_directory"));
            } finally {
                choosingFile = false;
                actions.openFile().setEnabled(true);
            }
        }).execute();
    }

    private void showFileChooser(File root) {
        if (fullscreen && !nativeFullscreen) {
            graphicsDevice.setFullScreenWindow(null);
        }

        JFileChooser fileChooser = new JFileChooser(root);
        fileChooser.setPreferredSize(new Dimension(800, 600));

        Action details = fileChooser.getActionMap().get("viewTypeDetails");
        if (details != null) {
            details.actionPerformed(null);
        }

        fileChooser.setFileFilter(new FileNameExtensionFilter(I18n.text("ui.supported_files"), SUPPORTED_FORMATS));
        fileChooser.setFileSelectionMode(FILES_AND_DIRECTORIES);

        int result = fileChooser.showOpenDialog(frame);
        if (result == JFileChooser.APPROVE_OPTION) {
            openFile(fileChooser.getSelectedFile());
        } else {
            imageComponent.setAnimationPaused(false);
        }

        if (fullscreen && !nativeFullscreen) {
            graphicsDevice.setFullScreenWindow(frame);
        }
        frame.requestFocus();
    }

    public void addBookmark() {
        if (displayedFrame == null || displayedFrame.isPreview()) {
            return;
        }
        ViewerFrame selected = displayedFrame;
        BookState state = selected.bookState();
        session.libraryTask(store -> store.bookmarkWork(state.getTarget()), work -> {
            if (displayedFrame != selected) {
                return;
            }
            String name = (String) JOptionPane.showInputDialog(frame, I18n.text("bookmarks.name"),
                    I18n.text("bookmarks.add"), JOptionPane.PLAIN_MESSAGE, null, null,
                    work.defaultName(state.getPageNumber()));
            if (name != null && !name.isBlank()) {
                session.addBookmark(selected, name.strip(), work);
            }
        }, this::showPersistenceWarning);
    }

    private void changeBookmarks(Consumer<ReaderStore> change) {
        session.changeBookmarks(change, this::showBookmarks, this::showPersistenceWarning);
    }

    private void deleteBookmark(long id) {
        changeBookmarks(store -> store.deleteBookmark(id));
    }

    @Override
    public void showBookmarks(List<Bookmark> entries) {
        bookmarks = entries;
        if (menuBar instanceof MenuBar menu) {
            menu.showBookmarks(entries, bookmark -> {
                imageComponent.setAnimationPaused(true);
                session.openBookmark(bookmark.getId());
            });
        }
        if (bookmarkPanel != null) {
            bookmarkPanel.showBookmarks(entries, this::deleteBookmark);
        }
    }

    public void manageBookmarks() {
        bookmarkPanel = new BookmarkPanel(this::deleteBookmark, () -> changeBookmarks(ReaderStore::clearBookmarks), bookmarks);
        try {
            JOptionPane.showMessageDialog(frame, bookmarkPanel, I18n.text("bookmarks.manage"), JOptionPane.PLAIN_MESSAGE);
        } finally {
            bookmarkPanel = null;
        }
    }

    public void choosePage() {
        if (displayedFrame == null) {
            return;
        }
        JSpinner page = new JSpinner(new SpinnerNumberModel(
                displayedFrame.getFirstPage(), 1, displayedFrame.getPageCount(), 1));
        UiText.accessible(page, "ui.page_number");
        while (JOptionPane.showConfirmDialog(frame, page,
                I18n.text("reading.goTo", displayedFrame.getPageCount()),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            try {
                page.commitEdit();
                int number = ((Number) page.getValue()).intValue();
                if (number < 1 || number > displayedFrame.getPageCount()) {
                    throw new ParseException("Out of range", 0);
                }
                session.goToPage(number);
                return;
            } catch (ParseException exception) {
                DialogUtils.showError(frame, I18n.text("reading.invalidPage", displayedFrame.getPageCount()));
            }
        }
    }

    private void swipePage(boolean left) {
        if (displayedFrame == null) {
            return;
        }
        boolean comics = displayedFrame.getReadingMode() == ReadingMode.COMICS;
        if (left == comics) {
            showNextImage();
        } else {
            showPreviousImage();
        }
    }

    public void showNextImage() {
        session.next();
    }

    public void showPreviousImage() {
        session.previous();
    }

    public void showFirstImage() {
        session.first();
    }

    public void showLastImage() {
        session.last();
    }

    public void showNextVolume() {
        session.nextVolume();
    }

    public void showPrevVolume() {
        session.previousVolume();
    }

    public void scrollPage(int orientation, int direction) {
        if (!scrollPane.isShowing() || MenuSelectionManager.defaultManager().getSelectedPath().length != 0) {
            return;
        }

        ReaderGestures.scrollByUnit(scrollPane, orientation, direction);
    }

    public void fitHeight() {
        imageComponent.setFitMode(FitMode.FIT_HEIGHT);
        saveSettings();
        refreshControls();
    }

    public void fitWidth() {
        imageComponent.setFitMode(FitMode.FIT_WIDTH);
        saveSettings();
        refreshControls();
    }

    public void fitScreen() {
        imageComponent.setFitMode(FitMode.FIT_SCREEN);
        saveSettings();
        refreshControls();
    }

    public void zoomIn() {
        imageComponent.zoomAtCenter(1.1, scrollPane);
        saveSettings();
        refreshControls();
    }

    public void zoomOut() {
        imageComponent.zoomAtCenter(1 / 1.1, scrollPane);
        saveSettings();
        refreshControls();
    }

    public void shiftPairing() {
        session.shiftPairing();
    }

    public void toggleTwoPageMode() {
        session.toggleTwoPageMode();
    }

    public void setComicsReadingMode() {
        session.setComicsReadingMode();
    }

    public void setMangaReadingMode() {
        session.setMangaReadingMode();
    }

    public boolean setTheme(ThemeMode mode) {
        if (!applyTheme(mode.resolve(UiUtils.currentTheme()))) {
            return false;
        }
        preferences.setThemeMode(mode);
        themeMonitor.setMode(mode);
        saveSettings();
        return true;
    }

    private boolean applyTheme(ViewerTheme theme) {
        if (theme == UiUtils.currentTheme()) {
            return true;
        }
        MenuSelectionManager.defaultManager().clearSelectedPath();
        if (!UiUtils.installTheme(theme)) {
            DialogUtils.showError(frame, I18n.text("ui.unable_to_apply_the_selected_theme"));
            return false;
        }
        JMenuBar nativeMenu = PlatformUi.usesScreenMenuBar() ? frame.getJMenuBar() : null;
        if (nativeMenu != null) {
            frame.setJMenuBar(null);
        }
        try {
            SwingUtilities.updateComponentTreeUI(frame);
            for (Window window : frame.getOwnedWindows()) {
                if (window.isDisplayable()) {
                    SwingUtilities.updateComponentTreeUI(window);
                }
            }
        } finally {
            if (nativeMenu != null) {
                SwingUtilities.updateComponentTreeUI(nativeMenu);
                frame.setJMenuBar(nativeMenu);
            }
        }
        configureViewerSurfaces();
        preferences.setTheme(theme);
        return true;
    }

    public void reportIssue() {
        DialogUtils.reportIssue(frame);
    }

    public void translationGuide() {
        DialogUtils.translationGuide(frame);
    }

    public void showAboutDialog() {
        showAbout(frame);
    }

    public void resetComicDatabase() {
        if (resetting || profileSwitchPending) {
            return;
        }
        Object[] options = {I18n.text("ui.reset_and_quit"), I18n.text("ui.cancel")};
        int choice = JOptionPane.showOptionDialog(frame,
                I18n.text("reset.confirmAll"),
                I18n.text("ui.reset_comic_database_label"), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE,
                null, options, options[1]);
        if (choice != 0) {
            return;
        }
        resetting = true;
        frame.setEnabled(false);
        frame.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        libraryController.resetAndClose(() -> {
            themeMonitor.close();
            System.exit(0);
        }, message -> {
            resetting = false;
            frame.setEnabled(true);
            showError(message);
        });
    }

    public void exit() {
        if (exiting || resetting || profileSwitchPending) {
            return;
        }

        // Native Quit can arrive again while the modal dialog runs its event loop.
        exiting = true;
        if (!libraryController.confirmExit(frame)) {
            exiting = false;
            return;
        }

        themeMonitor.close();
        frame.setEnabled(false);
        libraryController.stopImportThen(() -> session.close(() -> System.exit(0)));
    }

    public void exitFullscreen() {
        if (thumbnailPanel != null && thumbnailPanel.isGridMode()) {
            thumbnailPanel.setGridMode(false);
            return;
        }
        if (fullscreen) {
            toggleFullscreen();
        }
    }

    public void toggleFullscreen() {
        if (nativeFullscreen) {
            FlatNativeMacLibrary.toggleWindowFullScreen(frame);
            return;
        }

        boolean enter = !fullscreen;
        frame.setVisible(false);
        frame.dispose();
        frame.setUndecorated(enter);
        graphicsDevice.setFullScreenWindow(enter ? frame : null);
        menuBar.setVisible(!enter);
        updateFullscreen(enter);
        frame.setVisible(true);
        frame.requestFocusInWindow();
    }

    private void updateFullscreen(boolean active) {
        if (fullscreen == active) {
            return;
        }

        fullscreen = active;
        thumbnailPanel.setGridMode(false);
        navigationPanel.setVisible(!active);
        thumbnailPanel.setFullscreen(active);
        refreshControls();
    }

    public void configureViewerSurfaces() {
        Color background = UIManager.getColor("Viewer.background");
        if (background == null) {
            background = UIManager.getColor("Panel.background");
        }

        Container contentPane = frame.getContentPane();
        contentPane.setBackground(background);

        Border empty = BorderFactory.createEmptyBorder();
        scrollPane.setBorder(empty);
        scrollPane.setViewportBorder(empty);
        scrollPane.setOpaque(true);
        imageComponent.setOpaque(true);
        imageComponent.setBackground(background);
        scrollPane.setBackground(background);

        JViewport viewport = scrollPane.getViewport();
        viewport.setOpaque(true);
        viewport.setBackground(background);
    }

    private void saveSettings() {
        if (!applyingSettings) {
            session.saveSettings(currentSettings());
        }
    }

    @Override
    public ReaderSettings currentSettings() {
        FitMode fit = beforePreview == null ? imageComponent.getFitMode() : beforePreview.getFitMode();
        double scale = beforePreview == null ? imageComponent.getScale() : beforePreview.getScale();
        double zoom = fit == FitMode.ORIGINAL ? scale : 1.0;
        return preferences.toBuilder().theme(UiUtils.currentTheme()).fitMode(fit).zoom(zoom)
                .lastDirectory(lastDirectory).thumbnailsVisible(thumbnailsVisible).groupRecentByFolder(groupRecentByFolder).build();
    }

    public void showSettings() {
        if (!resetting) {
            new SettingsDialog(frame, this, keyBindings).setVisible(true);
        }
    }

    @Override
    public void applySettings(ReaderSettings selected, Runnable success, Consumer<String> failure) {
        if (database == null) {
            failure.accept(I18n.text("settings.storageUnavailable"));
            return;
        }
        ViewerTheme theme = selected.getThemeMode().resolve(UiUtils.currentTheme());
        ReaderSettings saved = selected.toBuilder().theme(theme).build();
        applyingSettings = true;
        session.saveSettings(saved, () -> {
            applyingSettings = false;
            preferences = saved;
            if (!I18n.language().getId().equals(saved.getLanguage())) {
                I18n.select(saved.getLanguage());
                UiText.refresh();
            }
            refreshShortcuts();
            thumbnailsVisible = saved.isThumbnailsVisible();
            thumbnailPanel.setExpanded(thumbnailsVisible);
            actions.toggleThumbnails().putValue(Action.SELECTED_KEY, thumbnailsVisible);
            session.configureDefaults(saved);
            themeMonitor.setMode(saved.getThemeMode());
            applyTheme(theme);
            if (menuBar instanceof MenuBar menu) {
                menu.showTheme(saved.getThemeMode());
            }
            success.run();
        }, message -> {
            applyingSettings = false;
            failure.accept(message);
        });
    }

    @Override
    public Path dataDirectory() {
        return database == null ? null : database.getParent();
    }

    @Override
    public void scanLibrary(Path directory, Component anchor) {
        libraryController.importFromSettings(directory, anchor);
    }

    @Override
    public void switchDataDirectory(Path target, boolean existing, Runnable accepted) {
        if (resetting || profileSwitchPending || database == null || StorageUtils.isDirectoryOverridden()) {
            return;
        }
        profileSwitchPending = true;
        CompletableFuture.runAsync(() -> {
            try {
                ProfileManager.validateTarget(database, target, existing);
            } catch (IOException exception) {
                throw new IllegalStateException(exception.getMessage(), exception);
            }
        }).whenComplete((_, error) -> SwingUtilities.invokeLater(() -> {
            if (error != null) {
                profileSwitchPending = false;
                DialogUtils.showError(frame, I18n.text("errors.selectData", error.getCause().getMessage()));
                return;
            }
            accepted.run();
            resetting = true;
            frame.setEnabled(false);
            themeMonitor.close();
            libraryController.stopImportThen(() -> switchProfile(target, existing));
        }));
    }

    private void switchProfile(Path target, boolean existing) {
        session.close(() -> CompletableFuture.runAsync(() -> {
            try {
                ProfileManager.switchProfile(StorageUtils.standardDirectory(), database, target, existing);
            } catch (IOException exception) {
                throw new IllegalStateException(exception.getMessage(), exception);
            }
        }).whenComplete((_, failure) -> SwingUtilities.invokeLater(() -> {
            if (failure != null) {
                DialogUtils.showError(frame, I18n.text("profile.failed", failure.getCause().getMessage()));
            }
            System.exit(failure == null ? 0 : 1);
        })));
    }

    void refreshShortcuts() {
        Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getPermanentFocusOwner();
        KeyBindings.Context context;
        if (focus instanceof JTextComponent) {
            context = KeyBindings.Context.EDITING;
        } else if (displayedFrame != null) {
            context = KeyBindings.Context.READING;
        } else {
            context = KeyBindings.Context.BROWSING;
        }
        keyBindings.apply(frame.getRootPane(), preferences.getShortcuts(), context);
    }

    void refreshControls() {
        if (actions == null) {
            return;
        }
        refreshShortcuts();
        ViewerActionState.apply(actions, displayedFrame, imageComponent.getFitMode(), fullscreen);
        actions.exitFullscreen().setEnabled(fullscreen || (thumbnailPanel != null && thumbnailPanel.isGridMode()));
        actions.openPageGrid().setEnabled(displayedFrame != null && thumbnailPanel != null
                && thumbnailPanel.isVisible() && !thumbnailPanel.isOpening());
    }

    private void showReadingSurface(List<PageRef> pages) {
        thumbnailPanel.showSpread(pages, displayedFrame.getFirstPage(), displayedFrame.getLastPage(),
                displayedFrame.isPreview());
        thumbnailPanel.setExpanded(thumbnailsVisible);
        thumbnailPanel.setVisible(true);
        readerSurface.showReading();
        frame.setTitle(displayedFrame.getTitle());
        frame.validate();
    }

    @Override
    public void showPreview(ViewerFrame preview, List<PageRef> pages) {
        applyFrame(preview, pages);
    }

    @Override
    public void showFrame(ViewerFrame viewerFrame) {
        applyFrame(viewerFrame, completedPages);
    }

    private void applyFrame(ViewerFrame viewerFrame, List<PageRef> pages) {
        frame.setCursor(Cursor.getDefaultCursor());
        boolean refining = viewerFrame.isRefinementOf(displayedFrame);
        if (viewerFrame.isPreview() && beforePreview == null) {
            beforePreview = imageComponent.captureView(scrollPane);
        }
        if (initialFit != null && !refining) {
            imageComponent.restoreView(initialFit, 1.0);
        } else if (!refining && displayedFrame != null && (displayedFrame.isPreview()
                || !displayedFrame.getPageKey().equals(viewerFrame.getPageKey()))) {
            imageComponent.restorePageFit();
        }
        initialFit = null;
        if (refining) {
            thumbnailPanel.refineSpread(displayedFrame, viewerFrame);
        }
        displayedFrame = viewerFrame;
        if (!viewerFrame.isPreview()) {
            completedFrame = viewerFrame;
            beforePreview = null;
        }
        showReadingSurface(pages);
        if (refining) {
            imageComponent.refineSpread(viewerFrame.getSpread());
        } else {
            imageComponent.setSpreadAndCenter(viewerFrame.getSpread(), scrollPane);
        }
        navigationPanel.updateState(viewerFrame);
        refreshControls();
        if (viewerFrame.isPreview()) {
            return;
        }

        String openedDirectory = normalizedPath(viewerFrame.getDirectory());
        if (!openedDirectory.equals(lastDirectory)) {
            lastDirectory = openedDirectory;
            saveSettings();
        }
        session.remember(viewerFrame);
    }

    private void discardPreview() {
        if (beforePreview == null) {
            return;
        }
        displayedFrame = completedFrame;
        if (completedFrame == null) {
            thumbnailPanel.showPages(List.of());
            thumbnailPanel.setVisible(false);
            readerSurface.showWelcome();
            frame.setTitle(I18n.text("brand.name"));
            imageComponent.restoreView(beforePreview, null, scrollPane);
        } else {
            showReadingSurface(completedPages);
            imageComponent.restoreView(beforePreview, completedFrame.getSpread(), scrollPane);
        }
        beforePreview = null;
    }

    @Override
    public void showAnimations(PageKey page, List<AnimatedPage> animations) {
        if (displayedFrame != null && page.equals(displayedFrame.getPageKey())) {
            imageComponent.setAnimations(animations);
        }
    }

    @Override
    public void useDefaultScale(FitMode mode) {
        initialFit = mode;
    }

    @Override
    public void showBoundaryHint(String message) {
        readerSurface.showBoundaryHint(message);
    }

    @Override
    public void showOpening() {
        if (thumbnailPanel != null) {
            thumbnailPanel.setOpening(true);
            refreshControls();
        }
        showLoading();
    }

    @Override
    public void showLoading() {
        if (thumbnailPanel != null) {
            thumbnailPanel.setGridMode(false);
        }
        imageComponent.setAnimationPaused(true);
        frame.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        if (navigationPanel != null) {
            navigationPanel.setLoading(true);
        }
        if (readerSurface != null) {
            readerSurface.setLoading(true);
        }
    }

    @Override
    public void showRecentBooks(List<RecentBook> books) {
        if (readerSurface != null) {
            readerSurface.showRecentBooks(books);
        }
        if (menuBar instanceof MenuBar menu) {
            menu.showRecentBooks(books);
        }
    }

    @Override
    public void showPages(List<PageRef> pages) {
        completedPages = pages;
    }

    @Override
    public void showPersistenceWarning(String message) {
        DialogUtils.showError(frame, message);
    }

    @Override
    public void showError(String message) {
        discardPreview();
        if (thumbnailPanel != null) {
            thumbnailPanel.setOpening(false);
        }
        if (navigationPanel != null) {
            navigationPanel.updateState(displayedFrame);
        }
        imageComponent.setAnimationPaused(thumbnailPanel != null && thumbnailPanel.isGridMode());
        frame.setCursor(Cursor.getDefaultCursor());
        refreshControls();
        if (readerSurface != null) {
            readerSurface.setLoading(false);
        }
        DialogUtils.showError(frame, message);
    }

}
